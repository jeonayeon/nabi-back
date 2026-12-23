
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

//레벨테스트 문제 사전 생성용 코
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import com.fasterxml.jackson.core.type.TypeReference;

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
	 // 발표용 사전 생성 문제 재사용 (삭제 필요)
	 // ========================================
	
	 @Transactional
	 public LevelTestStartResponseDto startPreGeneratedTest(
	         Long memberId,
	         Long sourceSessionId,
	         LevelTestStartRequestDto request
	 ) {
	
	     // 1. 기존 응시 세션 조회
	     LevelTestSession sourceSession =
	             sessionRepository
	                     .findBySessionIdAndMember_MemberId(
	                             sourceSessionId,
	                             memberId
	                     )
	                     .orElse(null);
	
	     if (sourceSession == null) {
	         return null;
	     }
	
	     // 2. 학년 일치 여부
	     if (!request.getGradeLevel()
	             .equals(sourceSession.getGradeLevel())) {
	         return null;
	     }
	
	     // 3. 기존 학습 목표 및 범위 확인
	     Map<String, Object> sourceScope;
	
	     try {
	         sourceScope = objectMapper.readValue(
	                 sourceSession.getScopeJson(),
	                 new TypeReference<Map<String, Object>>() {}
	         );
	     } catch (JsonProcessingException e) {
	         return null;
	     }
	
	     if (sourceScope == null
	             || !request.getGoal().equals(sourceScope.get("goal"))) {
	         return null;
	     }
	
	     Object scopeObject = sourceScope.get("scopes");
	
	     if (!(scopeObject instanceof Map)) {
	         return null;
	     }
	
	     Map<?, ?> sourceScopes = (Map<?, ?>) scopeObject;
	
	     for (String subjectCode : request.getSubjects()) {
	
	         if (!request.getScopes()
	                 .get(subjectCode)
	                 .equals(sourceScopes.get(subjectCode))) {
	
	             return null;
	         }
	     }
	
	     // 4. 사전 생성된 전체 문항 조회
	     List<LevelTestSessionQuestion> sourceQuestions =
	             sessionQuestionRepository.findSessionQuestions(
	                     sourceSessionId,
	                     memberId
	             );
	
	     List<Question> selectedQuestions = new ArrayList<>();
	
	     Set<Long> selectedQuestionIds = new HashSet<>();
	
	     // 5. 선택한 과목별 15문항 추출
	     for (String subjectCode : request.getSubjects()) {
	
	         String dbSubjectCode =
	                 LevelTestSubjectCode.toDb(subjectCode);
	
	         List<Question> subjectQuestions =
	                 sourceQuestions.stream()
	                         .map(LevelTestSessionQuestion::getQuestion)
	                         .filter(q ->
	                                 dbSubjectCode.equals(
	                                         q.getSubjectCode()
	                                                 .getSubjectCode()
	                                 )
	                         )
	                         .filter(q ->
	                                 Boolean.TRUE.equals(q.getIsActive())
	                         )
	                         .filter(q ->
	                                 "LEVEL_TEST_AI".equals(q.getSourceType())
	                         )
	                         .filter(q ->
	                                 "MULTIPLE_CHOICE".equals(q.getQuestionType())
	                         )
	                         .filter(q ->
	                                 request.getGradeLevel().equals(q.getGradeLevel())
	                         )
	                         .filter(q ->
	                                 q.getOwnerMember() != null
	                                 && memberId.equals(
	                                         q.getOwnerMember().getMemberId()
	                                 )
	                         )
	                         .filter(q -> q.getDifficulty() != null)
	                         .sorted(
	                                 Comparator.comparing(
	                                         Question::getDifficulty
	                                 )
	                         )
	                         .limit(15)
	                         .collect(Collectors.toList());
	
	         // 과목별 15문항이 없으면 기존 AI 생성 사용
	         if (subjectQuestions.size() != 15) {
	             return null;
	         }
	
	         // 중복 문항 방지
	         for (Question question : subjectQuestions) {
	
	             if (!selectedQuestionIds.add(question.getQuestionId())) {
	                 return null;
	             }
	
	             selectedQuestions.add(question);
	         }
	     }
	
	     // 6. 회원 조회
	     Member member = memberRepository.findById(memberId)
	             .orElseThrow(() ->
	                     new ResponseStatusException(
	                             HttpStatus.UNAUTHORIZED,
	                             "회원 정보가 존재하지 않습니다."
	                     )
	             );
	
	     // 7. 새로운 응시 조건 구성
	     Map<String, Object> scopeData = new HashMap<>();
	
	     scopeData.put("goal", request.getGoal());
	     scopeData.put("scopes", request.getScopes());
	
	     int timeLimitMinutes =
	             request.getSubjects().size()
	             * TIME_LIMIT_PER_SUBJECT;
	
	     // 8. 새로운 응시 세션 생성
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
	
	     // 9. 기존 문제와 새로운 응시 세션 연결
	     List<LevelTestSessionQuestion> sessionQuestions =
	             new ArrayList<>();
	
	     int questionOrder = 1;
	
	     for (Question question : selectedQuestions) {
	
	         LevelTestSessionQuestion sessionQuestion =
	                 LevelTestSessionQuestion.builder()
	                         .session(session)
	                         .question(question)
	                         .questionOrder(questionOrder++)
	                         .build();
	
	         sessionQuestions.add(sessionQuestion);
	     }
	
	     sessionQuestionRepository.saveAll(sessionQuestions);
	     sessionQuestionRepository.flush();
	
	     // 10. 사전 생성 문제 사용 로그
	     log.info(
	             "레벨테스트 사전 생성 문제 사용: "
	             + "memberId={}, sourceSessionId={}, "
	             + "sessionId={}, questionCount={}",
	             memberId,
	             sourceSessionId,
	             session.getSessionId(),
	             sessionQuestions.size()
	     );
	
	     // 11. 시작 응답 반환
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
