
package com.nabi.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.leveltest.LevelTestGenerateResponseDto;
import com.nabi.dto.leveltest.LevelTestGenerateResponseDto.GeneratedQuestion;
import com.nabi.dto.leveltest.LevelTestStartRequestDto;
import com.nabi.dto.leveltest.LevelTestStartResponseDto;

import com.nabi.entity.LevelTestSession;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.Member;
import com.nabi.entity.Question;
import com.nabi.entity.Subject;

import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.LevelTestSessionQuestionRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.QuestionRepository;
import com.nabi.repository.SubjectRepository;
import com.nabi.util.LevelTestSubjectCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

//레벨테스트 문제 사전 생성용 코드
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Value;

@Slf4j
@Service
@RequiredArgsConstructor
public class LevelTestPersistenceService {

    private final MemberRepository memberRepository;

    private final SubjectRepository subjectRepository;

    private final QuestionRepository questionRepository;

    private final LevelTestSessionRepository sessionRepository;

    private final LevelTestSessionQuestionRepository sessionQuestionRepository;
    
    // 과목당 시험 제한 시간
    private static final int TIME_LIMIT_PER_SUBJECT = 30;

    private final ObjectMapper objectMapper;

    // 사전 생성 문제의 학년
    @Value("${level-test.pre-generated.grade:11}")
    private Integer preGeneratedGrade;

    // 사전 생성 문제의 학습 범위
    @Value("${level-test.pre-generated.scope:ALL}")
    private String preGeneratedScope;

    // ========================================
    // 1. 레벨테스트 DB 저장
    // ========================================

    @Transactional
    public LevelTestStartResponseDto saveLevelTest(
            Long memberId,
            LevelTestStartRequestDto request,
            List<LevelTestGenerateResponseDto> generatedResults
    ) {

        // 1-1. 생성 결과 확인
        validateGeneratedResults(
                request,
                generatedResults
        );

        // 1-2. 회원 조회
        Member member =
                memberRepository.findById(memberId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "회원 정보가 존재하지 않습니다."
                                )
                        );

        // 1-3. 응시 조건 JSON 구성
        Map<String, Object> scopeData = new HashMap<>();

        scopeData.put("goal", request.getGoal());

        scopeData.put("scopes", request.getScopes());
        
        // 선택 과목 수에 따른 시험 제한 시간
        int timeLimitMinutes =
                request.getSubjects().size()
                * TIME_LIMIT_PER_SUBJECT;

        // 제한 시간을 초 단위로 변환
        int remainingSeconds =
                timeLimitMinutes * 60;

        // 1-4. 레벨테스트 응시 세션 생성
        LevelTestSession session =
                LevelTestSession.builder()
                        .member(member)
                        .gradeLevel(request.getGradeLevel())
                        .subjectsJson(
                                toJson(request.getSubjects())
                        )
                        .scopeJson(
                                toJson(scopeData)
                        )
                        .status("IN_PROGRESS")
                        .timeLimitMinutes(timeLimitMinutes)
                        .remainingSeconds(remainingSeconds)
                        .timerStartedAt(null)
                        .startedAt(LocalDateTime.now())
                        .score("{}")
                        .build();

        session = sessionRepository.save(session);

        // 1-5. 생성 문제 및 세션 연결 목록
        List<LevelTestSessionQuestion> sessionQuestions =
                new ArrayList<>();

        int questionOrder = 1;

        // 1-6. 과목별 문제 저장
        for (LevelTestGenerateResponseDto generated :
                generatedResults) {

        	Subject subject =
        	        subjectRepository.findById(

        	                LevelTestSubjectCode.toDb(
        	                        generated.getSubjectCode()
        	                )

        	        )
        	        .orElseThrow(() ->
        	                new ResponseStatusException(
        	                        HttpStatus.BAD_REQUEST,
        	                        "과목 정보가 존재하지 않습니다."
        	                )
        	        );

            List<GeneratedQuestion> generatedQuestions =
                    new ArrayList<>(generated.getQuestions());

            // 기초 → 보통 → 심화 순서 유지
            generatedQuestions.sort(
                    Comparator.comparing(
                            GeneratedQuestion::getDifficulty
                    )
            );

            for (GeneratedQuestion item : generatedQuestions) {

                // 1-7. 문제 Entity 생성
                Question question = Question.builder()
                        .ownerMember(member)
                        .subjectCode(subject)
                        .gradeLevel(request.getGradeLevel())
                        .unitName(item.getUnitName())
                        .title(item.getTitle())
                        .passage(item.getPassage())
                        .questionText(item.getQuestionText())
                        .questionType("MULTIPLE_CHOICE")
                        .choices(toJson(item.getChoices()))
                        .correctAnswer(item.getCorrectAnswer())
                        .explanation(item.getExplanation())
                        .difficulty(item.getDifficulty())
                        .sourceType("LEVEL_TEST_AI")
                        .isActive(true)
                        .hint1(null)
                        .hint2(null)
                        .hint3(null)
                        .build();

                question = questionRepository.save(question);

                // 1-8. 응시 세션과 문제 연결
                LevelTestSessionQuestion sessionQuestion =
                        LevelTestSessionQuestion.builder()
                                .session(session)
                                .question(question)
                                .questionOrder(questionOrder++)
                                .build();

                sessionQuestions.add(sessionQuestion);
            }
        }

        // 1-9. 전체 출제 문항 저장
        sessionQuestionRepository.saveAll(
                sessionQuestions
        );

        // 1-10. DB 제약 조건 확인을 위한 Flush
        sessionQuestionRepository.flush();

        log.info(
                "레벨테스트 저장 처리 완료: "
                + "memberId={}, sessionId={}, "
                + "subjectCount={}, questionCount={}",
                memberId,
                session.getSessionId(),
                request.getSubjects().size(),
                sessionQuestions.size()
        );

        // 1-11. 시작 응답 생성
        return LevelTestStartResponseDto.builder()
                .success(true)
                .sessionId(session.getSessionId())
                .gradeLevel(session.getGradeLevel())
                .subjects(request.getSubjects())
                .questionsPerSubject(15)
                .totalQuestionCount(sessionQuestions.size())
                .status(session.getStatus())
                .message("레벨테스트가 생성되었습니다.")
                .build();
    }
	
	 // ========================================
	 // 발표용 사전 생성 공용 문제 출제(삭제 필요)
	 // ========================================
	
	 @Transactional
	 public LevelTestStartResponseDto startPreGeneratedTest(
	         Long memberId,
	         LevelTestStartRequestDto request
	 ) {
	
	     // 1. 사전 생성 문제의 출제 조건 확인
		 // 설정된 학년 / 내신 / 설정된 학습 범위

		 if (!preGeneratedGrade.equals(request.getGradeLevel())) {
		     return null;
		 }
	
	     if (!"NAESIN".equals(request.getGoal())) {
	         return null;
	     }
	
	     for (String subjectCode : request.getSubjects()) {

    	    if (!preGeneratedScope.equals(
    	            request.getScopes().get(subjectCode))) {
    	        return null;
    	    }
    	}
	
	     // 2. 선택 과목별 사전 생성 공용 문제 조회
	
	     List<Question> selectedQuestions = new ArrayList<>();
	
	     for (String subjectCode : request.getSubjects()) {
	
	         String dbSubjectCode =
	                 LevelTestSubjectCode.toDb(subjectCode);
	
	         List<Question> subjectQuestions =
	                 questionRepository.findLevelTestPresetQuestions(
	                         request.getGradeLevel(),
	                         dbSubjectCode
	                 );
	
	         // 과목마다 정확히 15문제가 준비되어 있어야 함
	         if (subjectQuestions.size() != 15) {
	
	             log.warn(
	                     "레벨테스트 사전 생성 문제 수 불일치: "
	                     + "subject={}, count={}",
	                     subjectCode,
	                     subjectQuestions.size()
	             );
	
	             return null;
	         }
	
	         // 난이도별 출제 구성 확인
	         long basicCount = subjectQuestions.stream()
	                 .filter(q -> Integer.valueOf(1).equals(q.getDifficulty()))
	                 .count();
	
	         long normalCount = subjectQuestions.stream()
	                 .filter(q -> Integer.valueOf(2).equals(q.getDifficulty()))
	                 .count();
	
	         long advancedCount = subjectQuestions.stream()
	                 .filter(q -> Integer.valueOf(3).equals(q.getDifficulty()))
	                 .count();
	
	         if (basicCount != 5
	                 || normalCount != 6
	                 || advancedCount != 4) {
	
	             log.warn(
	                     "레벨테스트 사전 생성 문제 난이도 구성 불일치: {}",
	                     subjectCode
	             );
	
	             return null;
	         }
	
	         selectedQuestions.addAll(subjectQuestions);
	     }
	
	     // 3. 실제 응시 회원 조회
	
	     Member member = memberRepository.findById(memberId)
	             .orElseThrow(() ->
	                     new ResponseStatusException(
	                             HttpStatus.UNAUTHORIZED,
	                             "회원 정보가 존재하지 않습니다."
	                     )
	             );
	
	     // 4. 실제 응시 조건 구성
	
	     Map<String, Object> scopeData = new HashMap<>();
	
	     scopeData.put("goal", request.getGoal());
	     scopeData.put("scopes", request.getScopes());
	
	     int timeLimitMinutes =
	             request.getSubjects().size()
	             * TIME_LIMIT_PER_SUBJECT;
	
	     // 5. 새로운 응시 세션 생성
	
	     LevelTestSession session =
	             LevelTestSession.builder()
	                     .member(member)
	                     .gradeLevel(request.getGradeLevel())
	                     .subjectsJson(toJson(request.getSubjects()))
	                     .scopeJson(toJson(scopeData))
	                     .status("IN_PROGRESS")
	                     .timeLimitMinutes(timeLimitMinutes)
	                     .remainingSeconds(timeLimitMinutes * 60)
	                     .timerStartedAt(null)
	                     .startedAt(LocalDateTime.now())
	                     .score("{}")
	                     .build();
	
	     session = sessionRepository.save(session);
	
	     // 6. 공용 문제를 실제 응시 회원의 문제로 복사
	
	     List<LevelTestSessionQuestion> sessionQuestions =
	             new ArrayList<>();
	
	     int questionOrder = 1;
	
	     for (Question preset : selectedQuestions) {
	
	         Question question = Question.builder()
	                 .ownerMember(member)
	                 .subjectCode(preset.getSubjectCode())
	                 .gradeLevel(preset.getGradeLevel())
	                 .unitName(preset.getUnitName())
	                 .title(preset.getTitle())
	                 .passage(preset.getPassage())
	                 .questionText(preset.getQuestionText())
	                 .questionType(preset.getQuestionType())
	                 .choices(preset.getChoices())
	                 .correctAnswer(preset.getCorrectAnswer())
	                 .explanation(preset.getExplanation())
	                 .difficulty(preset.getDifficulty())
	                 .sourceType("LEVEL_TEST_AI")
	                 .isActive(true)
	                 .hint1(preset.getHint1())
	                 .hint2(preset.getHint2())
	                 .hint3(preset.getHint3())
	                 .build();
	
	         question = questionRepository.save(question);
	
	         // 7. 실제 응시 세션과 회원별 문제 연결
	
	         LevelTestSessionQuestion sessionQuestion =
	                 LevelTestSessionQuestion.builder()
	                         .session(session)
	                         .question(question)
	                         .questionOrder(questionOrder++)
	                         .build();
	
	         sessionQuestions.add(sessionQuestion);
	     }
	
	     // 8. 출제 문항 저장
	
	     sessionQuestionRepository.saveAll(sessionQuestions);
	     sessionQuestionRepository.flush();
	
	     // 9. 사전 생성 공용 문제 출제 로그
	
	     log.info(
	             "레벨테스트 공용 사전 생성 문제 사용: "
	             + "memberId={}, sessionId={}, questionCount={}",
	             memberId,
	             session.getSessionId(),
	             sessionQuestions.size()
	     );
	
	     // 10. 시작 응답 반환
	
	     return LevelTestStartResponseDto.builder()
	             .success(true)
	             .sessionId(session.getSessionId())
	             .gradeLevel(session.getGradeLevel())
	             .subjects(request.getSubjects())
	             .questionsPerSubject(15)
	             .totalQuestionCount(sessionQuestions.size())
	             .status(session.getStatus())
	             .message("레벨테스트가 생성되었습니다.")
	             .build();
	 	}
	 //(삭제 필요)

    // ========================================
    // 2. 저장 전 생성 결과 검증
    // ========================================

    private void validateGeneratedResults(
            LevelTestStartRequestDto request,
            List<LevelTestGenerateResponseDto> results
    ) {

        if (results == null
                || results.size() != request.getSubjects().size()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "전체 과목의 문제가 생성되지 않았습니다."
            );
        }

        for (int i = 0; i < results.size(); i++) {

            LevelTestGenerateResponseDto result =
                    results.get(i);

            if (result == null
                    || !Boolean.TRUE.equals(result.getSuccess())
                    || !request.getSubjects().get(i)
                            .equals(result.getSubjectCode())
                    || !request.getGradeLevel()
                            .equals(result.getGradeLevel())
                    || result.getQuestions() == null
                    || result.getQuestions().size() != 15) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "생성 문제 정보가 올바르지 않습니다."
                );
            }
        }
    }


    // ========================================
    // 3. JSON 문자열 변환
    // ========================================

    private String toJson(Object value) {

        try {

            return objectMapper.writeValueAsString(value);

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 JSON 변환에 실패했습니다.",
                    e
            );
        }
    }
}
