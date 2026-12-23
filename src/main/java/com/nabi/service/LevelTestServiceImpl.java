
package com.nabi.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.HashMap;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.client.AiLevelTestClient;

import com.nabi.dto.leveltest.LevelTestOptionsDto;
import com.nabi.dto.leveltest.LevelTestOptionsDto.GradeOption;
import com.nabi.dto.leveltest.LevelTestOptionsDto.Option;

import com.nabi.dto.leveltest.LevelTestGenerateRequestDto;
import com.nabi.dto.leveltest.LevelTestGenerateResponseDto;

import com.nabi.dto.leveltest.LevelTestStartRequestDto;
import com.nabi.dto.leveltest.LevelTestStartResponseDto;
import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.LevelTestSessionQuestionRepository;
import com.nabi.repository.LevelTestAnswerRepository;

import com.nabi.entity.LevelTestSession;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.Question;

import com.nabi.dto.leveltest.LevelTestSolveResponseDto;
import com.nabi.dto.leveltest.LevelTestQuestionDto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.entity.Subject;

import com.nabi.repository.MemberRepository;
import com.nabi.repository.SubjectRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;

import com.nabi.dto.leveltest.LevelTestAnswerRequestDto;
import com.nabi.dto.leveltest.LevelTestAnswerResponseDto;

import java.time.Duration;

import com.nabi.dto.leveltest.LevelTestTimerResponseDto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import com.nabi.util.LevelTestSubjectCode;

import com.nabi.dto.leveltest.LevelTestSubmitResponseDto;

import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.SubjectScore;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.WeakUnit;

// 레벨테스트 문제 사전 생성용 코드
import org.springframework.beans.factory.annotation.Value;

@Slf4j
@Service
@RequiredArgsConstructor
public class LevelTestServiceImpl implements LevelTestService {

    private final MemberRepository memberRepository;

    private final SubjectRepository subjectRepository;

    private final AiLevelTestClient aiLevelTestClient;

    private final LevelTestPersistenceService persistenceService;

    private final LevelTestSessionRepository sessionRepository;

    private final LevelTestSessionQuestionRepository sessionQuestionRepository;

    private final LevelTestAnswerRepository answerRepository;
    
    private final LevelTestWrongNoteSaveService levelTestWrongNoteSaveService;

    private final ObjectMapper objectMapper;
    
    // 발표용 사전 생성 문제 사용 여부 (삭제필요)
    @Value("${level-test.pre-generated.enabled:false}")
    private boolean preGeneratedEnabled;

    // 발표용 사전 생성 응시 세션 ID (삭제필요)
    @Value("${level-test.pre-generated.session-id:0}")
    private Long preGeneratedSessionId;


    // ========================================
    // 1. 레벨테스트 공통 정책
    // ========================================

    private static final int QUESTION_COUNT = 15;

    private static final int CHOICE_COUNT = 5;

    private static final List<String> SUBJECT_ORDER =
            List.of("KOR", "MATH", "ENG");

    private static final Set<String> VALID_GOALS =
            Set.of("NAESIN", "JEONGSI", "UNDECIDED");

    private static final Set<String> VALID_SCOPES =
            Set.of("SEMESTER_1", "MID_SEMESTER_2", "ALL");

    private static final Map<Integer, String> GRADE_NAMES =
            Map.of(
                    7, "중1",
                    8, "중2",
                    9, "중3",
                    10, "고1",
                    11, "고2",
                    12, "고3"
            );
    
    // 학습 목표 표시명
    private static final Map<String, String> GOAL_NAMES =
            Map.of(
                    "NAESIN", "내신",
                    "JEONGSI", "수능",
                    "UNDECIDED", "미정"
            );

    // 모르겠어요 답안 저장 코드
    private static final String UNKNOWN_ANSWER = "UNKNOWN";
    
    private static final Set<String> VALID_STUDENT_ANSWERS = Set.of("1", "2", "3", "4", "5", "UNKNOWN");

    // 과목당 시험 제한 시간(분)
    private static final int TIME_LIMIT_PER_SUBJECT = 30;

    // ========================================
    // 2. 레벨테스트 응시 조건 조회
    // ========================================

    @Override
    public LevelTestOptionsDto getOptions() {

        // 2-1. 학년 목록
        List<GradeOption> gradeOptions =
                new ArrayList<>();

        for (int grade = 7; grade <= 12; grade++) {

            gradeOptions.add(
                    GradeOption.builder()
                            .gradeLevel(grade)
                            .label(GRADE_NAMES.get(grade))
                            .build()
            );
        }

        // 2-2. 실제 DB 과목 목록
        Map<String, String> subjectNames =
                subjectRepository.findAll()
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        Subject::getSubjectCode,
                                        Subject::getName
                                )
                        );

        List<Option> subjectOptions =
                SUBJECT_ORDER.stream()

                        .filter(code ->
                                subjectNames.containsKey(
                                        LevelTestSubjectCode.toDb(code)
                                )
                        )

                        .map(code ->
                                Option.builder()

                                        .code(code)

                                        .label(
                                                subjectNames.get(
                                                        LevelTestSubjectCode.toDb(code)
                                                )
                                        )

                                        .build()
                        )

                        .collect(Collectors.toList());

        // 2-3. 학습 목표
        List<Option> goalOptions = List.of(
                option("NAESIN", "내신(수시)"),
                option("JEONGSI", "수능(정시)"),
                option("UNDECIDED", "아직 모르겠어요")
        );

        // 2-4. 학습 범위
        List<Option> scopeOptions = List.of(
                option("SEMESTER_1", "1학기 범위"),
                option(
                        "MID_SEMESTER_2",
                        "1학기~2학기 중간고사 범위"
                ),
                option("ALL", "전체 범위")
        );

        return LevelTestOptionsDto.builder()
                .success(true)
                .gradeOptions(gradeOptions)
                .subjectOptions(subjectOptions)
                .goalOptions(goalOptions)
                .scopeOptions(scopeOptions)
                .questionsPerSubject(QUESTION_COUNT)
                .estimatedMinutesMin(25)
                .estimatedMinutesMax(30)
                .build();
    }


    // ========================================
    // 3. 레벨테스트 시작
    // ========================================

    @Override
    public LevelTestStartResponseDto startTest(
            Long memberId,
            LevelTestStartRequestDto request
    ) {

        // 3-1. 회원 검증
        if (memberId == null
                || !memberRepository.existsById(memberId)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 정보를 확인할 수 없습니다."
            );
        }

        // 3-2. 응시 조건 검증
        validateStartRequest(request);

        // 3-3. 선택 과목 확인
        List<Subject> subjects =
                subjectRepository.findAllById(

                        request.getSubjects()
                                .stream()
                                .map(LevelTestSubjectCode::toDb)
                                .collect(Collectors.toList())

                );

        Map<String, String> subjectNames =
                subjects.stream()
                        .collect(
                                Collectors.toMap(
                                        Subject::getSubjectCode,
                                        Subject::getName
                                )
                        );

        if (subjectNames.size() != request.getSubjects().size()) {

            throw badRequest(
                    "등록되지 않은 과목이 포함되어 있습니다."
            );
        }
        
        // 발표용 사전 생성 문제 우선 사용 (삭제필요)
        if (preGeneratedEnabled
                && preGeneratedSessionId != null
                && preGeneratedSessionId > 0) {

            LevelTestStartResponseDto preGeneratedResult =
                    persistenceService.startPreGeneratedTest(
                            memberId,
                            preGeneratedSessionId,
                            request
                    );

            if (preGeneratedResult != null) {
                return preGeneratedResult;
            }

            log.info(
                    "사전 생성 문제 조건 불일치: 기존 AI 생성 방식 사용"
            );
        }//(삭제필요)

        // 3-4. 생성 결과 저장 목록
        List<LevelTestGenerateResponseDto> generatedResults =
                new ArrayList<>();

        // 3-5. 과목별 AI 문제 생성
        for (String subjectCode : request.getSubjects()) {

            LevelTestGenerateRequestDto aiRequest =
                    LevelTestGenerateRequestDto.builder()
                            .gradeLevel(request.getGradeLevel())
                            .gradeName(
                                    GRADE_NAMES.get(
                                            request.getGradeLevel()
                                    )
                            )
                            .subjectCode(subjectCode)
                            .subjectName(
                                    subjectNames.get(
                                            LevelTestSubjectCode.toDb(subjectCode)
                                    )
                            )
                            .goal(request.getGoal())
                            .scope(
                                    request.getScopes()
                                            .get(subjectCode)
                            )
                            .questionCount(QUESTION_COUNT)
                            .questionType("MULTIPLE_CHOICE")
                            .choiceCount(CHOICE_COUNT)
                            .build();

            LevelTestGenerateResponseDto generated =
                    aiLevelTestClient.generate(aiRequest);

            generatedResults.add(generated);
        }

        // 3-6. 전체 과목 생성 성공 후 DB 저장
        return persistenceService.saveLevelTest(
                memberId,
                request,
                generatedResults
        );
    }


    // ========================================
    // 4. 테스트 시작 요청 검증
    // ========================================

    private void validateStartRequest(
            LevelTestStartRequestDto request
    ) {

        if (request == null) {

            throw badRequest(
                    "레벨테스트 요청 정보가 없습니다."
            );
        }

        // 4-1. 학년 확인
        if (request.getGradeLevel() == null
                || !GRADE_NAMES.containsKey(
                        request.getGradeLevel()
                )) {

            throw badRequest(
                    "지원하지 않는 학년입니다."
            );
        }

        // 4-2. 과목 선택 여부
        if (request.getSubjects() == null
                || request.getSubjects().isEmpty()
                || request.getSubjects().size() > 3) {

            throw badRequest(
                    "과목을 1개 이상 3개 이하로 선택해 주세요."
            );
        }

        // 4-3. 과목 코드 및 중복 확인
        Set<String> selectedSubjects = new HashSet<>();

        for (String subjectCode : request.getSubjects()) {

            if (!SUBJECT_ORDER.contains(subjectCode)) {

                throw badRequest(
                        "지원하지 않는 과목입니다."
                );
            }

            if (!selectedSubjects.add(subjectCode)) {

                throw badRequest(
                        "중복된 과목이 존재합니다."
                );
            }
        }

        // 4-4. 목표 검증
        if (request.getGoal() == null
                || !VALID_GOALS.contains(request.getGoal())) {

            throw badRequest(
                    "학습 목표를 선택해 주세요."
            );
        }

        // 4-5. 선택 과목과 학습 범위 비교
        if (request.getScopes() == null
                || !selectedSubjects.equals(
                        request.getScopes().keySet()
                )) {

            throw badRequest(
                    "선택한 모든 과목의 학습 범위를 지정해 주세요."
            );
        }

        // 4-6. 학습 범위 코드 검증
        for (String scope : request.getScopes().values()) {

            if (scope == null
                    || !VALID_SCOPES.contains(scope)) {

                throw badRequest(
                        "지원하지 않는 학습 범위입니다."
                );
            }
        }
    }


    // ========================================
    // 5. 공통 함수
    // ========================================

    private Option option(
            String code,
            String label
    ) {

        return Option.builder()
                .code(code)
                .label(label)
                .build();
    }

    private ResponseStatusException badRequest(
            String message
    ) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }
    

	 // ========================================
	 // 6. 레벨테스트 응시 정보 및 문제 조회
	 // ========================================
	
	 @Override
	 @Transactional(readOnly = true)
	 public LevelTestSolveResponseDto getSolve(
	         Long memberId,
	         Long sessionId
	 ) {
	
	     // 6-1. 응시 세션 및 소유 회원 확인
	     LevelTestSession session =
	             sessionRepository
	                     .findBySessionIdAndMember_MemberId(
	                             sessionId,
	                             memberId
	                     )
	                     .orElseThrow(() ->
	                             new ResponseStatusException(
	                                     HttpStatus.NOT_FOUND,
	                                     "레벨테스트 응시 정보를 찾을 수 없습니다."
	                             )
	                     );
	
	     // 6-2. 응시 가능한 상태 확인
	     if (!"IN_PROGRESS".equals(session.getStatus())) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "이미 제출되었거나 응시할 수 없는 테스트입니다."
	         );
	     }
	     
	     // 6-2-1. 시험 시간 초기화 여부 확인
	     if (session.getRemainingSeconds() == null) {

	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "시험 시간을 먼저 시작해 주세요."
	         );
	     }

	     // 6-2-2. 시험 시간 초과 여부 확인
	     if (calculateRemainingSeconds(
	             session,
	             LocalDateTime.now()
	     ) <= 0) {

	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "시험 시간이 종료되었습니다."
	         );
	     }

	     // 6-2-3. 시험 시작 전 및 일시정지 상태 차단
	     if (session.getTimerStartedAt() == null) {

	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "시험 시간을 먼저 시작해 주세요."
	         );
	     }
	
	     // 6-3. 선택 과목 JSON 변환
	     List<String> subjects = readLevelTestJson(
	             session.getSubjectsJson(),
	             new TypeReference<List<String>>() {}
	     );
	
	     // 6-4. 학습 목표 및 범위 JSON 변환
	     Map<String, Object> scopeData = readLevelTestJson(
	             session.getScopeJson(),
	             new TypeReference<Map<String, Object>>() {}
	     );
	
	     String goal = (String) scopeData.get("goal");
	
	     Map<String, String> scopes =
	             objectMapper.convertValue(
	                     scopeData.get("scopes"),
	                     new TypeReference<Map<String, String>>() {}
	             );
	
	     // 6-5. 세션별 출제 문항 조회
	     List<LevelTestSessionQuestion> sessionQuestions =
	             sessionQuestionRepository.findSessionQuestions(
	                     sessionId,
	                     memberId
	             );
	
	     if (sessionQuestions.isEmpty()) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "출제된 문제가 존재하지 않습니다."
	         );
	     }
	
	     // 6-6. 기존 학생 답안 조회
	     List<LevelTestAnswer> savedAnswers =
	             answerRepository
	                     .findBySessionQuestion_Session_SessionId(
	                             sessionId
	                     );
	
	     // 6-7. 세션 문항 ID 기준 답안 매핑
	     Map<Long, LevelTestAnswer> answerMap =
	             new HashMap<>();
	
	     for (LevelTestAnswer answer : savedAnswers) {
	
	         Long sessionQuestionId =
	                 answer.getSessionQuestion()
	                         .getSessionQuestionId();
	
	         if (answerMap.putIfAbsent(
	                 sessionQuestionId,
	                 answer
	         ) != null) {
	
	             throw new IllegalStateException(
	                     "동일 문항에 중복 답안이 존재합니다."
	             );
	         }
	     }
	
	     // 6-8. 화면에 전달할 문제 목록
	     List<LevelTestQuestionDto> questionDtos =
	             new ArrayList<>();
	
	     int answeredCount = 0;
	
	     int unknownCount = 0;
	
	     Integer resumeQuestionOrder = null;
	
	     // 6-9. 개별 문제 및 학생 답안 구성
	     for (LevelTestSessionQuestion sessionQuestion :
	             sessionQuestions) {
	
	         Question question =
	                 sessionQuestion.getQuestion();
	
	         LevelTestAnswer savedAnswer =
	                 answerMap.get(
	                         sessionQuestion.getSessionQuestionId()
	                 );
	
	         String studentAnswer =
	                 savedAnswer == null
	                 ? null
	                 : savedAnswer.getStudentAnswer();
	
	         boolean unknown =
	                 UNKNOWN_ANSWER.equals(studentAnswer);
	
	         boolean answered =
	                 studentAnswer != null
	                 && Set.of("1", "2", "3", "4", "5")
	                         .contains(studentAnswer);
	
	         if (answered) {
	
	             answeredCount++;
	
	         } else if (unknown) {
	
	             unknownCount++;
	
	         } else if (resumeQuestionOrder == null) {
	
	             resumeQuestionOrder =
	                     sessionQuestion.getQuestionOrder();
	         }
	
	         // 객관식 선택지 JSON 변환
	         List<LevelTestQuestionDto.Choice> choices =
	                 readLevelTestJson(
	                         question.getChoices(),
	                         new TypeReference<
	                                 List<LevelTestQuestionDto.Choice>
	                         >() {}
	                 );
	
	         // 정답 및 해설을 제외한 학생용 DTO 생성
	         LevelTestQuestionDto dto =
	                 LevelTestQuestionDto.builder()
	                         .sessionQuestionId(
	                                 sessionQuestion.getSessionQuestionId()
	                         )
	                         .questionId(
	                                 question.getQuestionId()
	                         )
	                         .questionOrder(
	                                 sessionQuestion.getQuestionOrder()
	                         )
	                         .subjectCode(
                    	        LevelTestSubjectCode.toApi(
                    	                question.getSubjectCode()
                    	                        .getSubjectCode()
                    	        )
	                         )
	                         .subjectName(
	                                 question.getSubjectCode()
	                                         .getName()
	                         )
	                         .unitName(question.getUnitName())
	                         .title(question.getTitle())
	                         .passage(question.getPassage())
	                         .questionText(question.getQuestionText())
	                         .questionType(question.getQuestionType())
	                         .choices(choices)
	                         .studentAnswer(
	                                 answered ? studentAnswer : null
	                         )
	                         .answered(answered)
	                         .unknown(unknown)
	                         .build();
	
	         questionDtos.add(dto);
	     }
	
	     // 6-10. 진행률 계산
	     int totalQuestionCount =
	             questionDtos.size();
	
	     int respondedCount =
	             answeredCount + unknownCount;
	
	     int unansweredCount =
	             totalQuestionCount - respondedCount;
	
	     int progressRate =
	             (int) Math.round(
	                     respondedCount * 100.0
	                     / totalQuestionCount
	             );
	
	     // 모든 문항에 응답한 경우 마지막 문항 표시
	     if (resumeQuestionOrder == null) {
	
	         resumeQuestionOrder =
	                 questionDtos.get(
	                         questionDtos.size() - 1
	                 ).getQuestionOrder();
	     }
	
	     // 6-11. 응시 화면 응답 반환
	     return LevelTestSolveResponseDto.builder()
	             .success(true)
	             .sessionId(session.getSessionId())
	             .gradeLevel(session.getGradeLevel())
	             .gradeName(
	                     GRADE_NAMES.get(session.getGradeLevel())
	             )
	             .goal(goal)
	             .goalName(
	                     goal == null
	                     ? "미정"
	                     : GOAL_NAMES.getOrDefault(goal, "미정")
	             )
	             .subjects(subjects)
	             .scopes(scopes)
	             .status(session.getStatus())
	             .timeLimitMinutes(
	                     session.getTimeLimitMinutes()
	             )
	             .startedAt(session.getStartedAt())
	             .totalQuestionCount(totalQuestionCount)
	             .answeredCount(answeredCount)
	             .unknownCount(unknownCount)
	             .unansweredCount(unansweredCount)
	             .progressRate(progressRate)
	             .resumeQuestionOrder(resumeQuestionOrder)
	             .questions(questionDtos)
	             .build();
	 }
	
	
	 // ========================================
	 // 7. 레벨테스트 JSON 변환
	 // ========================================
	
	 private <T> T readLevelTestJson(
	         String json,
	         TypeReference<T> typeReference
	 ) {
	
	     if (json == null || json.isBlank()) {
	
	         throw new IllegalStateException(
	                 "레벨테스트 저장 정보가 존재하지 않습니다."
	         );
	     }
	
	     try {
	
	         return objectMapper.readValue(
	                 json,
	                 typeReference
	         );
	
	     } catch (JsonProcessingException e) {
	
	         throw new IllegalStateException(
	                 "레벨테스트 JSON 변환에 실패했습니다.",
	                 e
	         );
	     }
	 }
	 

	// ========================================
	// 8. 레벨테스트 학생 답안 자동 저장
	// ========================================

	@Override
	@Transactional
	public LevelTestAnswerResponseDto saveAnswer(
	        Long memberId,
	        Long sessionId,
	        Long sessionQuestionId,
	        LevelTestAnswerRequestDto request
	) {

	    // 8-1. 요청 데이터 검증
	    if (request == null
	            || request.getStudentAnswer() == null
	            || !VALID_STUDENT_ANSWERS.contains(
	                    request.getStudentAnswer()
	            )) {

	        throw badRequest(
	                "올바른 답안을 선택해 주세요."
	        );
	    }

	    String studentAnswer =
	            request.getStudentAnswer();


	    // 8-2. 응시 세션 조회 및 잠금
	    LevelTestSession session =
	            sessionRepository.findSessionForUpdate(
	                    sessionId,
	                    memberId
	            )
	            .orElseThrow(() ->
	                    new ResponseStatusException(
	                            HttpStatus.NOT_FOUND,
	                            "레벨테스트 응시 정보를 찾을 수 없습니다."
	                    )
	            );


	    // 8-3. 응시 상태 검증
	    if (!"IN_PROGRESS".equals(session.getStatus())) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "이미 제출된 테스트의 답안은 변경할 수 없습니다."
	        );
	    }
	    
	    // 시험 시간 초기화 여부 확인
	    if (session.getRemainingSeconds() == null) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "시험 시간을 먼저 시작해 주세요."
	        );
	    }

	    // 시험 시간 초과 여부 확인
	    if (calculateRemainingSeconds(
	            session,
	            LocalDateTime.now()
	    ) <= 0) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "시험 시간이 종료되었습니다."
	        );
	    }

	    // 일시정지 상태에서는 답안 저장 차단
	    if (session.getTimerStartedAt() == null) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "시험 시간을 먼저 시작해 주세요."
	        );
	    }


	    // 8-4. 응시 세션에 포함된 문항인지 확인
	    LevelTestSessionQuestion sessionQuestion =
	            sessionQuestionRepository
	                    .findBySessionQuestionIdAndSession_SessionIdAndSession_Member_MemberId(
	                            sessionQuestionId,
	                            sessionId,
	                            memberId
	                    )
	                    .orElseThrow(() ->
	                            new ResponseStatusException(
	                                    HttpStatus.NOT_FOUND,
	                                    "해당 응시 문항을 찾을 수 없습니다."
	                            )
	                    );

	    Question question =
	            sessionQuestion.getQuestion();


	    // 8-5. 객관식 문제 여부 검증
	    if (!"MULTIPLE_CHOICE".equals(
	            question.getQuestionType()
	    )) {

	        throw badRequest(
	                "객관식 문항만 답안을 저장할 수 있습니다."
	        );
	    }


	    // 8-6. 실제 선택지에 존재하는 답안인지 확인
	    if (!UNKNOWN_ANSWER.equals(studentAnswer)) {

	        List<LevelTestQuestionDto.Choice> choices =
	                readLevelTestJson(
	                        question.getChoices(),
	                        new TypeReference<
	                                List<LevelTestQuestionDto.Choice>
	                        >() {}
	                );

	        boolean validChoice =
	                choices.stream()
	                        .anyMatch(choice ->
	                                studentAnswer.equals(
	                                        choice.getValue()
	                                )
	                        );

	        if (!validChoice) {

	            throw badRequest(
	                    "해당 문항에 존재하지 않는 선택지입니다."
	            );
	        }
	    }


	    // 8-7. 기존 답안 조회
	    LevelTestAnswer answer =
	            answerRepository
	                    .findBySessionQuestion_SessionQuestionId(
	                            sessionQuestionId
	                    )
	                    .orElseGet(() ->
	                            LevelTestAnswer.builder()
	                                    .sessionQuestion(sessionQuestion)
	                                    .question(question)
	                                    .build()
	                    );


	    // 8-8. 기존 답안 변경 또는 최초 답안 저장
	    answer.setStudentAnswer(studentAnswer);

	    answer.setAnsweredAt(LocalDateTime.now());

	    // 실제 채점은 제출 시 수행
	    answer.setIsCorrect(null);

	    answer.setScore(null);


	    // 8-9. 답안 DB 저장
	    answer = answerRepository.saveAndFlush(answer);


	    // 8-10. 전체 응시 문항 수 조회
	    int totalQuestionCount =
	            Math.toIntExact(
	                    sessionQuestionRepository
	                            .countBySession_SessionId(sessionId)
	            );


	    // 8-11. 전체 저장 답안 조회
	    List<LevelTestAnswer> savedAnswers =
	            answerRepository
	                    .findBySessionQuestion_Session_SessionId(
	                            sessionId
	                    );


	    // 8-12. 답안 선택 및 모르겠어요 집계
	    int answeredCount = 0;

	    int unknownCount = 0;

	    for (LevelTestAnswer savedAnswer : savedAnswers) {

	        String savedValue =
	                savedAnswer.getStudentAnswer();

	        if (UNKNOWN_ANSWER.equals(savedValue)) {

	            unknownCount++;

	        } else if (
	                savedValue != null
	                && VALID_STUDENT_ANSWERS.contains(savedValue)
	        ) {

	            answeredCount++;
	        }
	    }


	    // 8-13. 진행률 계산
	    int respondedCount =
	            answeredCount + unknownCount;

	    int unansweredCount =
	            totalQuestionCount - respondedCount;

	    int progressRate =
	            totalQuestionCount == 0
	            ? 0
	            : (int) Math.round(
	                    respondedCount * 100.0
	                    / totalQuestionCount
	            );


	    // 8-14. 답안 상태 구분
	    boolean unknown =
	            UNKNOWN_ANSWER.equals(studentAnswer);

	    boolean answered =
	            !unknown;


	    // 8-15. 저장 완료 로그
	    log.info(
	            "레벨테스트 답안 저장 완료: "
	            + "memberId={}, sessionId={}, "
	            + "sessionQuestionId={}, answerId={}",
	            memberId,
	            sessionId,
	            sessionQuestionId,
	            answer.getAnswerId()
	    );


	    // 8-16. 답안 저장 결과 반환
	    return LevelTestAnswerResponseDto.builder()
	            .success(true)
	            .answerId(answer.getAnswerId())
	            .sessionId(session.getSessionId())
	            .sessionQuestionId(sessionQuestionId)
	            .questionOrder(
	                    sessionQuestion.getQuestionOrder()
	            )
	            .studentAnswer(
	                    answered ? studentAnswer : null
	            )
	            .answered(answered)
	            .unknown(unknown)
	            .answeredAt(answer.getAnsweredAt())
	            .totalQuestionCount(totalQuestionCount)
	            .answeredCount(answeredCount)
	            .unknownCount(unknownCount)
	            .unansweredCount(unansweredCount)
	            .progressRate(progressRate)
	            .message("답안이 저장되었습니다.")
	            .build();
	}
	

	// ========================================
	// 9. 레벨테스트 시간 관리 공통 함수
	// ========================================

	// 9-1. 응시 세션 조회 및 잠금
	private LevelTestSession getLockedSession(
	        Long memberId,
	        Long sessionId
	) {

	    return sessionRepository
	            .findSessionForUpdate(sessionId, memberId)
	            .orElseThrow(() ->
	                    new ResponseStatusException(
	                            HttpStatus.NOT_FOUND,
	                            "레벨테스트 응시 정보를 찾을 수 없습니다."
	                    )
	            );
	}


	// 9-2. 응시 상태 검증
	private void validateTimerSession(
	        LevelTestSession session
	) {

	    if (!"IN_PROGRESS".equals(session.getStatus())) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "이미 종료된 레벨테스트입니다."
	        );
	    }
	}


	// 9-3. 기존 세션 제한 시간 초기화
	private void initializeTimer(
	        LevelTestSession session
	) {

	    if (session.getTimeLimitMinutes() == null) {

	        List<String> subjects = readLevelTestJson(
	                session.getSubjectsJson(),
	                new TypeReference<List<String>>() {}
	        );

	        if (subjects.isEmpty()) {
	            throw new IllegalStateException(
	                    "선택된 과목이 존재하지 않습니다."
	            );
	        }

	        session.setTimeLimitMinutes(
	                subjects.size()
	                * TIME_LIMIT_PER_SUBJECT
	        );
	    }

	    if (session.getRemainingSeconds() == null) {

	        session.setRemainingSeconds(
	                session.getTimeLimitMinutes() * 60
	        );
	    }
	}


	// 9-4. 실제 남은 시험 시간 계산
	private int calculateRemainingSeconds(
	        LevelTestSession session,
	        LocalDateTime now
	) {

	    Integer remainingSeconds =
	            session.getRemainingSeconds();

	    if (remainingSeconds == null) {

	        throw new IllegalStateException(
	                "시험 시간이 초기화되지 않았습니다."
	        );
	    }

	    // 시작 전 또는 일시정지 상태
	    if (session.getTimerStartedAt() == null) {

	        return Math.max(0, remainingSeconds);
	    }

	    // 타이머 시작 이후 경과 시간
	    Duration elapsed = Duration.between(
	            session.getTimerStartedAt(),
	            now
	    );

	    long elapsedSeconds = 0;

	    if (!elapsed.isNegative()) {

	        elapsedSeconds = elapsed.getSeconds();

	        // 초 미만 경과 시간도 올림 처리
	        if (elapsed.getNano() > 0) {
	            elapsedSeconds++;
	        }
	    }

	    return (int) Math.max(
	            0L,
	            remainingSeconds - elapsedSeconds
	    );
	}


	// 9-5. 타이머 응답 DTO 생성
	private LevelTestTimerResponseDto buildTimerResponse(
	        LevelTestSession session,
	        LocalDateTime now,
	        String message
	) {

	    int remainingSeconds =
	            calculateRemainingSeconds(session, now);

	    boolean expired =
	            remainingSeconds <= 0;

	    boolean timerRunning =
	            session.getTimerStartedAt() != null
	            && !expired;

	    LocalDateTime expiresAt = null;

	    if (session.getTimerStartedAt() != null) {

	        expiresAt = session.getTimerStartedAt()
	                .plusSeconds(
	                        session.getRemainingSeconds()
	                );
	    }

	    return LevelTestTimerResponseDto.builder()
	            .success(true)
	            .sessionId(session.getSessionId())
	            .status(session.getStatus())
	            .timeLimitMinutes(
	                    session.getTimeLimitMinutes()
	            )
	            .remainingSeconds(remainingSeconds)
	            .timerRunning(timerRunning)
	            .expired(expired)
	            .timerStartedAt(
	                    session.getTimerStartedAt()
	            )
	            .expiresAt(expiresAt)
	            .serverTime(now)
	            .message(message)
	            .build();
	}


	// ========================================
	// 10. 타이머 시작 및 재시작
	// ========================================

	@Override
	@Transactional
	public LevelTestTimerResponseDto startTimer(
	        Long memberId,
	        Long sessionId
	) {

	    // 10-1. 응시 세션 조회 및 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);

	    // 10-2. 응시 상태 검증
	    validateTimerSession(session);

	    // 10-3. 기존 테스트 데이터 초기화
	    initializeTimer(session);

	    LocalDateTime now = LocalDateTime.now();

	    int remainingSeconds =
	            calculateRemainingSeconds(session, now);

	    // 10-4. 시간 초과 여부 확인
	    if (remainingSeconds <= 0) {

	        return buildTimerResponse(
	                session,
	                now,
	                "시험 시간이 종료되었습니다."
	        );
	    }

	    // 10-5. 이미 실행 중인 타이머 유지
	    // 새로고침 시 시험 시간 초기화 방지
	    if (session.getTimerStartedAt() != null) {

	        return buildTimerResponse(
	                session,
	                now,
	                "시험 시간이 진행 중입니다."
	        );
	    }

	    // 최초 시작인 경우 실제 시험 시작 시각 기록
	    if (session.getRemainingSeconds()
	            == session.getTimeLimitMinutes() * 60) {

	        session.setStartedAt(now);
	    }

	    // 10-6. 타이머 시작 또는 재시작
	    session.setTimerStartedAt(now);

	    sessionRepository.save(session);

	    return buildTimerResponse(
	            session,
	            now,
	            "시험 시간이 시작되었습니다."
	    );
	}


	// ========================================
	// 11. 타이머 일시정지
	// ========================================

	@Override
	@Transactional
	public LevelTestTimerResponseDto pauseTimer(
	        Long memberId,
	        Long sessionId
	) {

	    // 11-1. 응시 세션 조회 및 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);

	    // 11-2. 응시 상태 검증
	    validateTimerSession(session);

	    // 11-3. 제한 시간 초기화
	    initializeTimer(session);

	    LocalDateTime now = LocalDateTime.now();

	    // 11-4. 남은 시간 계산
	    int remainingSeconds =
	            calculateRemainingSeconds(session, now);

	    // 11-5. 시간 초과된 테스트 일시정지 차단
	    if (remainingSeconds <= 0) {

	        return buildTimerResponse(
	                session,
	                now,
	                "시험 시간이 종료되었습니다."
	        );
	    }

	    // 11-6. 이미 일시정지 상태인 경우
	    if (session.getTimerStartedAt() == null) {

	        return buildTimerResponse(
	                session,
	                now,
	                "시험 시간이 일시정지 상태입니다."
	        );
	    }

	    // 11-7. 남은 시간 저장
	    session.setRemainingSeconds(remainingSeconds);

	    // 11-8. 타이머 중지
	    session.setTimerStartedAt(null);

	    sessionRepository.save(session);

	    return buildTimerResponse(
	            session,
	            now,
	            "시험 시간이 중간 저장되었습니다."
	    );
	}

	// ========================================
	// 12. 현재 타이머 상태 조회
	// ========================================

	@Override
	@Transactional(readOnly = true)
	public LevelTestTimerResponseDto getTimer(
	        Long memberId,
	        Long sessionId
	) {

	    LevelTestSession session =
	            sessionRepository
	                    .findBySessionIdAndMember_MemberId(
	                            sessionId,
	                            memberId
	                    )
	                    .orElseThrow(() ->
	                            new ResponseStatusException(
	                                    HttpStatus.NOT_FOUND,
	                                    "레벨테스트 응시 정보를 찾을 수 없습니다."
	                            )
	                    );

	    validateTimerSession(session);

	    // 기존 세션 제한 시간 초기화
	    initializeTimer(session);

	    LocalDateTime now = LocalDateTime.now();

	    return buildTimerResponse(
	            session,
	            now,
	            "시험 시간 조회가 완료되었습니다."
	    );
	}
	

	// ========================================
	// 13. 레벨테스트 제출 및 자동 채점
	// ========================================

	@Override
	@Transactional
	public LevelTestSubmitResponseDto submitTest(
	        Long memberId,
	        Long sessionId
	) {

	    // 13-1. 응시 세션 조회 및 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);


	    // 13-2. 중복 제출 방지
	    // 이미 제출한 경우 기존 결과 반환
	    if (Set.of(
	            "SUBMITTED",
	            "ANALYZING",
	            "COMPLETED"
	    ).contains(session.getStatus())) {

	        return buildSubmitResponse(session);
	    }


	    // 13-3. 응시 상태 검증
	    validateTimerSession(session);

	    initializeTimer(session);

	    LocalDateTime now = LocalDateTime.now();

	    int remainingSeconds =
	            calculateRemainingSeconds(session, now);

	    boolean expired =
	            remainingSeconds <= 0;


	    // 13-4. 시험 시작 여부 확인
	    // 시간 초과 상태는 제출 허용
	    if (!expired
	            && session.getTimerStartedAt() == null) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "시험 시간을 먼저 시작해 주세요."
	        );
	    }


	    // 13-5. 전체 응시 문항 조회
	    List<LevelTestSessionQuestion> sessionQuestions =
	            sessionQuestionRepository
	                    .findSessionQuestions(
	                            sessionId,
	                            memberId
	                    );

	    if (sessionQuestions.isEmpty()) {

	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "채점할 문항이 존재하지 않습니다."
	        );
	    }


	    // 13-6. 학생 저장 답안 조회
	    List<LevelTestAnswer> savedAnswers =
	            answerRepository
	                    .findBySessionQuestion_Session_SessionId(
	                            sessionId
	                    );

	    Map<Long, LevelTestAnswer> answerMap =
	            new HashMap<>();

	    for (LevelTestAnswer answer : savedAnswers) {

	        Long sessionQuestionId =
	                answer.getSessionQuestion()
	                        .getSessionQuestionId();

	        if (answerMap.putIfAbsent(
	                sessionQuestionId,
	                answer
	        ) != null) {

	            throw new IllegalStateException(
	                    "동일 문항에 중복 답안이 존재합니다."
	            );
	        }
	    }


	    // 13-7. 전체 채점 집계 변수
	    int correctCount = 0;

	    int answeredCount = 0;

	    int unknownCount = 0;

	    int unansweredCount = 0;


	    // 과목별 집계
	    Map<String, SubjectScore> subjectMap =
	            new LinkedHashMap<>();

	    // 과목별 단원 집계
	    Map<String, Map<String, WeakUnit>> unitMap =
	            new LinkedHashMap<>();


	    // 13-8. 전체 문항 자동 채점
	    for (LevelTestSessionQuestion sessionQuestion :
	            sessionQuestions) {

	        Question question =
	                sessionQuestion.getQuestion();

	        Long sessionQuestionId =
	                sessionQuestion.getSessionQuestionId();

	        LevelTestAnswer answer =
	                answerMap.get(sessionQuestionId);

	        String studentAnswer =
	                answer == null
	                ? null
	                : answer.getStudentAnswer();

	        String correctAnswer =
	                question.getCorrectAnswer();


	        // DB 정답 데이터 검증
	        if (correctAnswer == null
	                || !Set.of(
	                        "1", "2", "3", "4", "5"
	                ).contains(correctAnswer.trim())) {

	            throw new IllegalStateException(
	                    "올바른 정답 데이터가 존재하지 않습니다. "
	                    + "questionId="
	                    + question.getQuestionId()
	            );
	        }


	        // 답안 상태 구분
	        boolean unknown =
	                UNKNOWN_ANSWER.equals(studentAnswer);

	        boolean answered =
	                studentAnswer != null
	                && Set.of(
	                        "1", "2", "3", "4", "5"
	                ).contains(studentAnswer);

	        boolean unanswered =
	                !unknown && !answered;

	        boolean correct =
	                answered
	                && correctAnswer.trim()
	                        .equals(studentAnswer);


	        // 전체 응답 수 집계
	        if (answered) {
	            answeredCount++;
	        }

	        if (unknown) {
	            unknownCount++;
	        }

	        if (unanswered) {
	            unansweredCount++;
	        }

	        if (correct) {
	            correctCount++;
	        }



		     // 미응답 문항의 답안 행 생성
		     if (answer == null) {
	
		         answer = LevelTestAnswer.builder()
	
		                 .sessionQuestion(sessionQuestion)
	
		                 .question(question)
	
		                 .studentAnswer(null)
	
		                 .answeredAt(null)
	
		                 .build();
	
		         savedAnswers.add(answer);
		     }
	
		     // 정답 및 오답 채점 결과 저장
		     answer.setIsCorrect(correct);
	
		     answer.setScore(
		             correct
		                 ? BigDecimal.ONE
		                 : BigDecimal.ZERO
		     );



	        // 과목 정보 조회
		    String subjectCode =
    	        LevelTestSubjectCode.toApi(
                	question.getSubjectCode()
                        .getSubjectCode()
	        );

	        String subjectName =
	                question.getSubjectCode()
	                        .getName();


	        // 단원 정보
	        String unitName =
	                question.getUnitName();

	        if (unitName == null || unitName.isBlank()) {

	            unitName = "미분류 단원";
	        }


	        // 13-9. 과목별 점수 집계
	        SubjectScore subjectScore =
	                subjectMap.computeIfAbsent(
	                        subjectCode,
	                        code -> SubjectScore.builder()
	                                .subjectCode(code)
	                                .subjectName(subjectName)
	                                .totalQuestionCount(0)
	                                .correctCount(0)
	                                .wrongCount(0)
	                                .unknownCount(0)
	                                .unansweredCount(0)
	                                .build()
	                );

	        subjectScore.setTotalQuestionCount(
	                subjectScore.getTotalQuestionCount() + 1
	        );

	        if (correct) {

	            subjectScore.setCorrectCount(
	                    subjectScore.getCorrectCount() + 1
	            );

	        } else {

	            subjectScore.setWrongCount(
	                    subjectScore.getWrongCount() + 1
	            );
	        }

	        if (unknown) {

	            subjectScore.setUnknownCount(
	                    subjectScore.getUnknownCount() + 1
	            );
	        }

	        if (unanswered) {

	            subjectScore.setUnansweredCount(
	                    subjectScore.getUnansweredCount() + 1
	            );
	        }


	        // 13-10. 단원별 약점 집계
	        Map<String, WeakUnit> subjectUnits =
	                unitMap.computeIfAbsent(
	                        subjectCode,
	                        code -> new LinkedHashMap<>()
	                );

	        final String currentUnitName = unitName;

	        WeakUnit unit =
	                subjectUnits.computeIfAbsent(
	                        currentUnitName,
	                        name -> WeakUnit.builder()
	                                .subjectCode(subjectCode)
	                                .subjectName(subjectName)
	                                .unitName(name)
	                                .totalQuestionCount(0)
	                                .correctCount(0)
	                                .wrongCount(0)
	                                .unknownCount(0)
	                                .unansweredCount(0)
	                                .build()
	                );

	        unit.setTotalQuestionCount(
	                unit.getTotalQuestionCount() + 1
	        );

	        if (correct) {

	            unit.setCorrectCount(
	                    unit.getCorrectCount() + 1
	            );

	        } else {

	            unit.setWrongCount(
	                    unit.getWrongCount() + 1
	            );
	        }

	        if (unknown) {

	            unit.setUnknownCount(
	                    unit.getUnknownCount() + 1
	            );
	        }

	        if (unanswered) {

	            unit.setUnansweredCount(
	                    unit.getUnansweredCount() + 1
	            );
	        }
	    }


	    // 13-11. 과목별 점수 환산
	    List<SubjectScore> subjectScores =
	            new ArrayList<>(subjectMap.values());

	    for (SubjectScore subjectScore : subjectScores) {

	        subjectScore.setScoreRate(
	                calculateScoreRate(
	                        subjectScore.getCorrectCount(),
	                        subjectScore.getTotalQuestionCount()
	                )
	        );
	    }


	    // 13-12. 약점 단원 목록 구성
	    List<WeakUnit> weakUnits =
	            new ArrayList<>();

	    for (Map<String, WeakUnit> subjectUnits :
	            unitMap.values()) {

	        for (WeakUnit unit : subjectUnits.values()) {

	            unit.setCorrectRate(
	                    calculateScoreRate(
	                            unit.getCorrectCount(),
	                            unit.getTotalQuestionCount()
	                    )
	            );

	            // 오답이 존재하는 단원만 추가
	            if (unit.getWrongCount() > 0) {

	                weakUnits.add(unit);
	            }
	        }
	    }

	    // 정답률이 낮은 단원부터 정렬
	    weakUnits.sort(
	            (a, b) -> a.getCorrectRate()
	                    .compareTo(b.getCorrectRate())
	    );


	    // 13-13. 전체 점수 집계
	    int totalQuestionCount =
	            sessionQuestions.size();

	    int wrongCount =
	            totalQuestionCount - correctCount;

	    ScoreSummary scoreSummary =
	            ScoreSummary.builder()
	                    .totalQuestionCount(totalQuestionCount)
	                    .correctCount(correctCount)
	                    .wrongCount(wrongCount)
	                    .answeredCount(answeredCount)
	                    .unknownCount(unknownCount)
	                    .unansweredCount(unansweredCount)
	                    .scoreRate(
	                            calculateScoreRate(
	                                    correctCount,
	                                    totalQuestionCount
	                            )
	                    )
	                    .subjectScores(subjectScores)
	                    .build();


	    // 13-14. 채점된 학생 답안 저장
	    answerRepository.saveAll(savedAnswers);
	    answerRepository.flush();

	    // 13-15. 레벨테스트 오답노트 자동 등록
	    int savedWrongNoteCount =
	            levelTestWrongNoteSaveService.saveWrongNotes(
	                    session,
	                    savedAnswers
	            );

	    log.info(
	            "레벨테스트 오답노트 자동 등록 완료: sessionId={}, savedCount={}",
	            sessionId,
	            savedWrongNoteCount
	    );


	    // 13-15. 실제 제출 시각 계산
	    LocalDateTime submittedAt = now;

	    if (expired
	            && session.getTimerStartedAt() != null) {

	        LocalDateTime deadline =
	                session.getTimerStartedAt()
	                        .plusSeconds(
	                                session.getRemainingSeconds()
	                        );

	        if (deadline.isBefore(now)) {

	            submittedAt = deadline;
	        }
	    }


	    // 13-16. 세션 채점 결과 저장
	    session.setScore(
	            writeLevelTestJson(scoreSummary)
	    );

	    session.setWeakUnits(
	            writeLevelTestJson(weakUnits)
	    );

	    session.setSubmittedAt(submittedAt);

	    // 제출 시 타이머 종료
	    session.setRemainingSeconds(remainingSeconds);

	    session.setTimerStartedAt(null);

	    // AI 분석 전 상태
	    session.setStatus("SUBMITTED");

	    sessionRepository.saveAndFlush(session);


	    // 13-17. 제출 완료 로그
	    log.info(
	            "레벨테스트 제출 완료: "
	            + "memberId={}, sessionId={}, "
	            + "correctCount={}, totalQuestionCount={}, "
	            + "expired={}",
	            memberId,
	            sessionId,
	            correctCount,
	            totalQuestionCount,
	            expired
	    );


	    // 13-18. 채점 결과 반환
	    return buildSubmitResponse(session);
	}
	
	// ========================================
	// 14. 100점 만점 점수 계산
	// ========================================

	private BigDecimal calculateScoreRate(
	        int correctCount,
	        int totalQuestionCount
	) {

	    if (totalQuestionCount == 0) {

	        return BigDecimal.ZERO.setScale(2);
	    }

	    return BigDecimal.valueOf(correctCount)
	            .multiply(BigDecimal.valueOf(100))
	            .divide(
	                    BigDecimal.valueOf(totalQuestionCount),
	                    2,
	                    RoundingMode.HALF_UP
	            );
	}
	
	// ========================================
	// 15. 레벨테스트 결과 JSON 변환
	// ========================================

	private String writeLevelTestJson(Object value) {

	    try {

	        return objectMapper.writeValueAsString(value);

	    } catch (JsonProcessingException e) {

	        throw new IllegalStateException(
	                "레벨테스트 결과 JSON 저장에 실패했습니다.",
	                e
	        );
	    }
	}
	
	// ========================================
	// 16. 레벨테스트 제출 결과 반환
	// ========================================

	private LevelTestSubmitResponseDto buildSubmitResponse(
	        LevelTestSession session
	) {

	    ScoreSummary score = readLevelTestJson(
	            session.getScore(),
	            new TypeReference<ScoreSummary>() {}
	    );

	    List<WeakUnit> weakUnits =
	            readLevelTestJson(
	                    session.getWeakUnits(),
	                    new TypeReference<List<WeakUnit>>() {}
	            );

	    return LevelTestSubmitResponseDto.builder()
	            .success(true)
	            .sessionId(session.getSessionId())
	            .status(session.getStatus())
	            .expired(
	                    Integer.valueOf(0)
	                            .equals(session.getRemainingSeconds())
	            )
	            .remainingSeconds(
	                    session.getRemainingSeconds()
	            )
	            .submittedAt(session.getSubmittedAt())
	            .score(score)
	            .weakUnits(weakUnits)
	            .message("레벨테스트 채점이 완료되었습니다.")
	            .build();
	}
	

	// ========================================
	// 17. 제한 시간 초과 자동 제출
	// ========================================

	@Override
	@Transactional
	public boolean autoSubmitIfExpired(
	        Long memberId,
	        Long sessionId
	) {

	    // 17-1. 응시 세션 조회 및 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);


	    // 17-2. 이미 종료된 시험 제외
	    if (!"IN_PROGRESS".equals(session.getStatus())) {

	        return false;
	    }


	    // 17-3. 시작 전 또는 일시정지된 시험 제외
	    if (session.getTimerStartedAt() == null
	            || session.getRemainingSeconds() == null) {

	        return false;
	    }


	    // 17-4. 현재 남은 시험 시간 계산
	    LocalDateTime now = LocalDateTime.now();

	    int remainingSeconds =
	            calculateRemainingSeconds(session, now);


	    // 17-5. 시간이 남아 있는 시험 제외
	    if (remainingSeconds > 0) {

	        return false;
	    }


	    // 17-6. 기존 제출 및 자동 채점 로직 실행
	    submitTest(memberId, sessionId);


	    // 17-7. 자동 제출 완료 로그
	    log.info(
	            "레벨테스트 시간 초과 자동 제출 처리: "
	            + "memberId={}, sessionId={}",
	            memberId,
	            sessionId
	    );

	    return true;
	}


}
