package com.nabi.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.grading.AiGradingQuestionDto;
import com.nabi.dto.grading.AiGradingRequestDto;
import com.nabi.dto.grading.AiGradingResponseDto;
import com.nabi.dto.grading.AiGradingResultDto;
import com.nabi.dto.grading.GradingStartContextDto;
import com.nabi.dto.recognition.AiChoiceDto;
import com.nabi.entity.GradingAttempt;
import com.nabi.entity.GradingResult;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.SubmittedQuestion;
import com.nabi.repository.GradingAttemptRepository;
import com.nabi.repository.GradingResultRepository;
import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.SubmittedQuestionRepository;
import com.nabi.service.credit.GradingCreditService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class GradingTransactionService {
	private final ProblemSubmissionRepository problemSubmissionRepository;
	private final SubmittedQuestionRepository submittedQuestionRepository;
	private final GradingAttemptRepository gradingAttemptRepository;
	private final GradingResultRepository gradingResultRepository;
	private final ObjectMapper objectMapper;
	private final WrongNoteSaveService wrongNoteSaveService;
	// AI 채점 크레딧 처리
	private final GradingCreditService gradingCreditService;

    // ========================================
    // 1. AI 채점 시작
    // ========================================
    @Transactional
    public GradingStartContextDto startGrading(Long memberId, Long submissionId, String requestKey) {
        // 1-1. 채점 요청 식별값 검증
        validateRequestKey(requestKey);

        // 1-2. 제출 정보 및 회원 소유권 확인
        ProblemSubmission submission = findOwnedSubmission(memberId, submissionId);

        // 1-3. 기존 성공한 채점 결과 확인
        Optional<GradingAttempt> successfulAttempt =
            gradingAttemptRepository
            .findTopBySubmission_SubmissionIdAndStatusOrderByAttemptIdDesc(
            submissionId,
            "SUCCESS"
        );
        if (successfulAttempt.isPresent()) {

            GradingAttempt completedAttempt = successfulAttempt.get();

            // 기존 채점 결과 조회
            List<GradingResult> existingResults = gradingResultRepository
                    .findByAttempt_AttemptIdOrderByQuestion_SortNoAsc(
                            completedAttempt.getAttemptId()
                    );

            // 기존 채점 결과 중 누락된 오답노트 저장
            wrongNoteSaveService.saveWrongNotes(submission, existingResults);

            // 기존 채점 결과 반환
            return buildExistingContext(
                    memberId,
                    submissionId,
                    completedAttempt,
                    "이미 채점이 완료된 제출입니다."
            );
        }

        // 1-4. 동일 요청 여부 확인
        Optional<GradingAttempt> sameRequest =
            gradingAttemptRepository
            .findTopBySubmission_SubmissionIdAndRequestKeyOrderByAttemptIdDesc(
            submissionId,
            requestKey
        );
        if (sameRequest.isPresent()) {
            return buildExistingContext(memberId, submissionId, sameRequest.get(), "이미 처리된 채점 요청입니다.");
        }

        // 1-5. 진행 중인 채점 작업 확인
        boolean gradingInProgress =
            gradingAttemptRepository
            .existsBySubmission_SubmissionIdAndStatusIn(
            submissionId,
            List.of(
                "PENDING",
                "PROCESSING"
            )
        );
        if (gradingInProgress) {
            GradingAttempt activeAttempt =
                gradingAttemptRepository
                .findTopBySubmission_SubmissionIdAndStatusOrderByAttemptIdDesc(
                submissionId,
                "PROCESSING"
            )
                .orElseGet(() ->
                gradingAttemptRepository
                .findTopBySubmission_SubmissionIdAndStatusOrderByAttemptIdDesc(
                    submissionId,
                    "PENDING"
                )
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "채점 진행 상태를 확인할 수 없습니다."
                    )
                )
            );
            return buildExistingContext(memberId, submissionId, activeAttempt, "이미 AI 채점이 진행 중입니다.");
        }

        // 1-6. 제출 상태 검증
        validateSubmission(submission);

        // 1-7. 과목 코드 조회
        String subjectCode = getSubjectCode(submission);

        // 1-8. 전체 문항 조회
        List<SubmittedQuestion> allQuestions =
            submittedQuestionRepository
            .findBySubmission_SubmissionIdOrderBySortNoAsc(submissionId);

        // 1-9. 전체 문항 확인 상태 검증
        validateQuestions(allQuestions);

        // 1-10. 채점 대상 문항 DTO 생성
        List<AiGradingQuestionDto> gradingQuestions = buildGradingQuestions(allQuestions);

        // ========================================
        // 2. 채점 시도 생성
        // ========================================
        LocalDateTime startedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        GradingAttempt attempt =
            GradingAttempt.builder()
            .submission(submission)
            .requestKey(requestKey)
            .status("PROCESSING")
            .startedAt(startedAt)
            .build();
        attempt = gradingAttemptRepository.save(attempt);

        // ========================================
        // 3. 제출 상태 변경
        // ========================================
        submission.setStatus("GRADING");

        // ========================================
        // 4. Python AI 요청 DTO 생성
        // ========================================
        AiGradingRequestDto aiRequest =
            AiGradingRequestDto.builder()
            .submissionId(submissionId)
            .attemptId(attempt.getAttemptId())
            .subjectCode(subjectCode)
            .questions(gradingQuestions)
            .build();
        
	    // ========================================
	    // AI 채점 크레딧 선차감
	    // ========================================
	    gradingCreditService.reserveCredits(
            memberId,
            aiRequest);
	    
        log.info(
            "AI 채점 시작: submissionId={}, "
            + "attemptId={}, questionCount={}",
            submissionId,
            attempt.getAttemptId(),
            gradingQuestions.size()
        );

        // ========================================
        // 5. 채점 시작 Context 반환
        // ========================================
        return GradingStartContextDto.builder()
            .memberId(memberId)
            .submissionId(submissionId)
            .attemptId(attempt.getAttemptId())
            .requestKey(requestKey)
            .status(attempt.getStatus())
            .newAttempt(true)
            .callRequired(true)
            .aiRequest(aiRequest)
            .message("AI 채점을 시작합니다.")
            .build();
    }

    // ========================================
    // 6. 채점 요청 식별값 검증
    // ========================================
    private void validateRequestKey(String requestKey) {
        if (
            requestKey == null
            || requestKey.isBlank()
            || requestKey.length() > 100
            || !requestKey.equals(requestKey.trim())
        ) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "채점 요청 식별값이 올바르지 않습니다.");
        }
    }

    // ========================================
    // 7. 제출 정보 및 회원 소유권 확인
    // ========================================
    private ProblemSubmission findOwnedSubmission(Long memberId, Long submissionId) {
        if (memberId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "회원 인증이 필요합니다.");
        }
        if (submissionId == null || submissionId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제출 ID가 올바르지 않습니다.");
        }

        // 기존 제출 정보 쓰기 잠금 재사용
        ProblemSubmission submission =
            problemSubmissionRepository
            .findByIdForUpdate(submissionId)
            .orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "문제 제출 정보가 존재하지 않습니다."
            )
        );
        if (submission.getMember() == null || !Objects.equals(submission.getMember().getMemberId(), memberId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "문제 제출 정보가 존재하지 않습니다.");
        }
        return submission;
    }

    // ========================================
    // 8. 기존 채점 Context 반환
    // ========================================
    private GradingStartContextDto buildExistingContext(
        Long memberId,
        Long submissionId,
        GradingAttempt attempt,
        String message
    ) {
        return GradingStartContextDto.builder()
            .memberId(memberId)
            .submissionId(submissionId)
            .attemptId(attempt.getAttemptId())
            .requestKey(attempt.getRequestKey())
            .status(attempt.getStatus())
            .newAttempt(false)
            .callRequired(false)
            .aiRequest(null)
            .message(message)
            .build();
    }

    // ========================================
    // 9. 제출 상태 검증
    // ========================================
    private void validateSubmission(ProblemSubmission submission) {
        if (!"CONFIRMED".equals(submission.getStatus()) || submission.getConfirmedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "인식 결과 최종 확인이 완료된 " + "제출만 채점할 수 있습니다.");
        }
        boolean retryInProgress =
            submittedQuestionRepository
            .existsBySubmission_SubmissionIdAndRecognitionRetryInProgressTrue(submission.getSubmissionId());
        if (retryInProgress) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "AI 재검사가 진행 중인 문항이 있습니다.");
        }
    }

    // ========================================
    // 10. 과목 코드 조회
    // ========================================
    private String getSubjectCode(ProblemSubmission submission) {

        if (submission.getSubjectCode() == null
                || submission.getSubjectCode().getSubjectCode() == null) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "채점 대상 과목 정보가 존재하지 않습니다."
            );
        }

        String subjectCode =
                submission.getSubjectCode().getSubjectCode();

        // DB 과목 코드를 AI 서버 과목 코드로 변환
        if ("KOREAN".equals(subjectCode)) {
            subjectCode = "KOR";

        } else if ("ENGLISH".equals(subjectCode)) {
            subjectCode = "ENG";
        }

        // 지원 과목 검증
        if (!List.of("KOR", "ENG", "MATH").contains(subjectCode)) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "지원하지 않는 채점 과목입니다."
            );
        }

        return subjectCode;
    }

    // ========================================
    // 11. 전체 문항 검증
    // ========================================
    private void validateQuestions(List<SubmittedQuestion> questions) {
        if (questions == null || questions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "채점할 문항이 존재하지 않습니다.");
        }
        int actualQuestionCount = 0;
        for (SubmittedQuestion question : questions) {
            // 최종 확인 여부 검증
            if (question.getReviewedAt() == null) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    question.getQuestionNo()
                    + "번 문항의 최종 확인이 "
                    + "완료되지 않았습니다."
                );
            }

            // 재검사 진행 여부 검증
            if (Boolean.TRUE.equals(question.getRecognitionRetryInProgress())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "AI 재검사가 진행 중인 문항이 있습니다.");
            }

            // 문제 내용 검증
            if (question.getQuestionText() == null || question.getQuestionText().isBlank()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, question.getQuestionNo() + "번 문항의 문제 내용이 없습니다.");
            }

            // GROUP 제외 실제 문항 수
            if (!"GROUP".equals(question.getQuestionType())) {
                actualQuestionCount++;
            }
        }
        if (actualQuestionCount == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "실제 채점 대상 문항이 존재하지 않습니다.");
        }
    }

    // ========================================
    // 12. 채점 대상 문항 DTO 생성
    // ========================================
    private List<AiGradingQuestionDto> buildGradingQuestions(List<SubmittedQuestion> allQuestions) {
        // 12-1. 전체 문항 ID 매핑
        Map<Long, SubmittedQuestion> questionMap = new HashMap<>();
        for (SubmittedQuestion question : allQuestions) {
            questionMap.put(question.getQuestionId(), question);
        }
        List<AiGradingQuestionDto> gradingQuestions = new ArrayList<>();

        // 12-2. 실제 채점 문항 변환
        for (SubmittedQuestion question : allQuestions) {
            // GROUP은 채점 대상에서 제외
            if ("GROUP".equals(question.getQuestionType())) {
                continue;
            }

            // 객관식 보기 JSON 변환
            List<AiChoiceDto> choices = parseChoices(question.getChoices());

            // 상위 공통 지문 구성
            String commonPassage = buildCommonPassage(question, questionMap);

            // 채점 문항 DTO 생성
            AiGradingQuestionDto gradingQuestion =
                AiGradingQuestionDto.builder()
                .questionId(question.getQuestionId())
                .questionNo(question.getQuestionNo())
                .questionType(question.getQuestionType())
                .passage(question.getPassage())
                .commonPassage(commonPassage)
                .questionText(question.getQuestionText())
                .choices(choices)
                .studentAnswer(question.getStudentAnswer())
                .studentSolution(question.getStudentSolution())
                .answerStatus(question.getAnswerStatus())
                .answerFailureType(question.getAnswerFailureType())
                .solutionStatus(question.getSolutionStatus())
                .unitName(question.getUnitName())
                .reviewed(question.getReviewedAt() != null)
                .build();
            validateGradingQuestion(gradingQuestion);
            gradingQuestions.add(gradingQuestion);
        }
        return gradingQuestions;
    }

    // ========================================
    // 13. 객관식 보기 JSON 변환
    // ========================================
    private List<AiChoiceDto> parseChoices(String choicesJson) {
        if (choicesJson == null || choicesJson.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<AiChoiceDto> choices = objectMapper.readValue(choicesJson, new TypeReference<List<AiChoiceDto>>() {});
            return choices == null ? new ArrayList<>() : choices;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "객관식 보기 데이터를 변환하지 못했습니다.", e);
        }
    }

    // ========================================
    // 14. 상위 공통 지문 구성
    // ========================================
    private String buildCommonPassage(SubmittedQuestion question, Map<Long, SubmittedQuestion> questionMap) {
        if (question.getParentQuestion() == null) {
            return null;
        }
        Long parentQuestionId = question.getParentQuestion().getQuestionId();
        SubmittedQuestion parent = questionMap.get(parentQuestionId);
        if (parent == null || !"GROUP".equals(parent.getQuestionType())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "상위 공통 지문 정보를 확인할 수 없습니다.");
        }
        List<String> passages = new ArrayList<>();
        if (parent.getQuestionText() != null && !parent.getQuestionText().isBlank()) {
            passages.add(parent.getQuestionText());
        }
        if (
            parent.getPassage() != null
            && !parent.getPassage().isBlank()
            && !Objects.equals(
                parent.getPassage(),
                parent.getQuestionText()
            )
        ) {
            passages.add(parent.getPassage());
        }
        return String.join("\n\n", passages);
    }

    // ========================================
    // 15. 개별 채점 요청 문항 검증
    // ========================================
    private void validateGradingQuestion(AiGradingQuestionDto question) {
        // 문제 번호 검증
        if (question.getQuestionNo() == null || question.getQuestionNo().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "문제 번호가 존재하지 않습니다.");
        }

        // 객관식 문항은 보기 검증
        if ("MULTIPLE_CHOICE".equals(question.getQuestionType())) {
            List<AiChoiceDto> choices = question.getChoices();
            if (choices == null || choices.size() < 2) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    question.getQuestionNo()
                    + "번 문항의 객관식 보기가 부족합니다."
                );
            }
            Set<Integer> choiceNumbers = new HashSet<>();
            for (AiChoiceDto choice : choices) {
                if (
                    choice == null
                    || choice.getNo() == null
                    || choice.getNo() <= 0
                    || choice.getText() == null
                    || choice.getText().isBlank()
                ) {
                    throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        question.getQuestionNo()
                        + "번 문항의 보기가 올바르지 않습니다."
                    );
                }
                if (!choiceNumbers.add(choice.getNo())) {
                    throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        question.getQuestionNo()
                        + "번 문항에 중복된 보기 번호가 있습니다."
                    );
                }
            }
        }
    }

    // ========================================
    // 16. AI 채점 성공 처리
    // ========================================
    @Transactional
    public void completeGrading(GradingStartContextDto context, AiGradingResponseDto response) {
        // 16-1. 제출 정보 및 회원 소유권 확인
        ProblemSubmission submission = findOwnedSubmission(context.getMemberId(), context.getSubmissionId());

        // 16-2. 채점 시도 조회
        GradingAttempt attempt = findGradingAttempt(context.getSubmissionId(), context.getAttemptId());

        // 16-3. 이미 완료된 채점은 중복 저장 방지
        if ("SUCCESS".equals(attempt.getStatus())) {
            return;
        }

        // 16-4. 현재 채점 진행 상태 검증
        if (
            !"PROCESSING".equals(attempt.getStatus())
            || !"GRADING".equals(submission.getStatus())
            || !Objects.equals(
                attempt.getRequestKey(),
                context.getRequestKey()
            )
        ) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "현재 채점 결과를 저장할 수 없는 상태입니다.");
        }

        // 16-5. AI 채점 응답 검증
        validateCompletionResponse(context, response);

        // 16-6. 기존 채점 결과 존재 여부 확인
        long existingResultCount = gradingResultRepository.countByAttempt_AttemptId(attempt.getAttemptId());
        if (existingResultCount > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 저장된 채점 결과가 존재합니다.");
        }

        // 16-7. 제출 문항 전체 조회
        List<SubmittedQuestion> allQuestions =
            submittedQuestionRepository
            .findBySubmission_SubmissionIdOrderBySortNoAsc(context.getSubmissionId());

        // 16-8. 제출 문항 ID 매핑
        Map<Long, SubmittedQuestion> questionMap = new HashMap<>();
        for (SubmittedQuestion question : allQuestions) {
            questionMap.put(question.getQuestionId(), question);
        }

        // 16-9. AI 요청 당시 문항 데이터 매핑
        Map<Long, AiGradingQuestionDto> requestQuestionMap = new HashMap<>();
        for (AiGradingQuestionDto question : context.getAiRequest().getQuestions()) {
            requestQuestionMap.put(question.getQuestionId(), question);
        }

        // 16-10. 저장할 채점 결과 목록
        List<GradingResult> gradingResults = new ArrayList<>();

        // 16-11. AI 채점 결과 Entity 변환
        for (AiGradingResultDto aiResult : response.getResults()) {
            // 원본 제출 문항 조회
            SubmittedQuestion question = questionMap.get(aiResult.getQuestionId());

            // AI 요청 당시 문항 조회
            AiGradingQuestionDto requestQuestion = requestQuestionMap.get(aiResult.getQuestionId());
            if (question == null || requestQuestion == null || "GROUP".equals(question.getQuestionType())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "채점 대상 문항 정보가 일치하지 않습니다.");
            }

            // 문제 스냅샷 생성
            String questionSnapshot = buildQuestionSnapshot(requestQuestion, aiResult);

            // 단원명 결정
            String unitName = aiResult.getUnitName();
            if (unitName == null || unitName.isBlank()) {
                unitName = requestQuestion.getUnitName();
            }

            // 채점 결과 Entity 생성
            GradingResult gradingResult =
                GradingResult.builder()
                .attempt(attempt)
                .question(question)
                .unitName(unitName)
                .questionSnapshot(questionSnapshot)
                .studentAnswer(requestQuestion.getStudentAnswer())
                .correctAnswer(aiResult.getCorrectAnswer())
                .explanation(aiResult.getExplanation())
                .isCorrect(aiResult.getIsCorrect())
                .score(aiResult.getScore())
                .feedback(aiResult.getFeedback())
                .status(aiResult.getStatus())
                .build();
            gradingResults.add(gradingResult);
        }

	     // ========================================
	     // 17. 채점 결과 DB 저장
	     // ========================================
	     List<GradingResult> savedResults =
	             gradingResultRepository.saveAll(gradingResults);

	     gradingResultRepository.flush();
	  
		 // ========================================
		 // 문항별 크레딧 차감 확정 및 복구
		 // ========================================
		 gradingCreditService.completeCredits(
		         context,
		         response);

	     // ========================================
	     // 17-1. 오답노트 자동 저장
	     // ========================================
	     int savedWrongNoteCount =
	             wrongNoteSaveService.saveWrongNotes(submission, savedResults);

	     log.info(
	             "채점 결과 기반 오답노트 저장: submissionId={}, savedCount={}",
	             submission.getSubmissionId(),
	             savedWrongNoteCount
	     );

        // ========================================
        // 18. 채점 시도 상태 변경
        // ========================================
        LocalDateTime finishedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        attempt.setStatus("SUCCESS");
        attempt.setFinishedAt(finishedAt);

        // ========================================
        // 19. 문제 제출 상태 변경
        // ========================================
        submission.setStatus("GRADED");

        // DB 반영 오류 확인
        gradingResultRepository.flush();

        // ========================================
        // 20. 채점 완료 로그
        // ========================================
        log.info(
            "AI 채점 결과 저장 완료: submissionId={}, "
            + "attemptId={}, questionCount={}, "
            + "correctCount={}, incorrectCount={}, "
            + "ungradableCount={}",
            context.getSubmissionId(),
            context.getAttemptId(),
            gradingResults.size(),
            response.getCorrectCount(),
            response.getIncorrectCount(),
            response.getUngradableCount()
        );
    }

    // ========================================
    // 21. 채점 완료 응답 검증
    // ========================================
    private void validateCompletionResponse(GradingStartContextDto context, AiGradingResponseDto response) {
        if (context.getAiRequest() == null || response == null || !Boolean.TRUE.equals(response.getSuccess())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 채점이 정상적으로 완료되지 않았습니다.");
        }

        // 제출 ID 및 채점 시도 ID 검증
        if (
            !Objects.equals(
                context.getSubmissionId(),
                response.getSubmissionId()
            )
            || !Objects.equals(
                context.getAttemptId(),
                response.getAttemptId()
            )
        ) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 채점 응답의 식별 정보가 일치하지 않습니다.");
        }
        List<AiGradingQuestionDto> requestQuestions = context.getAiRequest().getQuestions();
        List<AiGradingResultDto> results = response.getResults();

        // 채점 문항 수 검증
        if (
            requestQuestions == null
            || requestQuestions.isEmpty()
            || results == null
            || results.size() != requestQuestions.size()
        ) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 채점 결과 문항 수가 일치하지 않습니다.");
        }

        // 요청 문항 ID 목록
        Set<Long> requestIds =
            requestQuestions.stream()
            .map(AiGradingQuestionDto::getQuestionId)
            .collect(Collectors.toSet());
        Set<Long> resultIds = new HashSet<>();
        for (AiGradingResultDto result : results) {
            if (result == null || result.getQuestionId() == null || !resultIds.add(result.getQuestionId())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "누락되거나 중복된 채점 결과가 존재합니다.");
            }

            // 정상 채점 또는 채점 불가만 저장 허용
            if (!"SUCCESS".equals(result.getStatus()) && !"UNGRADABLE".equals(result.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "채점에 실패한 문항이 존재합니다.");
            }
        }

        // 요청 및 응답 문항 일치 여부 검증
        if (!requestIds.equals(resultIds)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "요청 문항과 채점 결과가 일치하지 않습니다.");
        }

        // 실패 문항 수 검증
        if (!Integer.valueOf(0).equals(response.getFailedCount())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 채점에 실패한 문항이 존재합니다.");
        }
    }

    // ========================================
    // 22. 채점 당시 문제 스냅샷 생성
    // ========================================
    private String buildQuestionSnapshot(AiGradingQuestionDto question, AiGradingResultDto aiResult) {
        Map<String, Object> snapshot = new HashMap<>();

        // 스냅샷 버전
        snapshot.put("snapshotVersion", 1);

        // 문제 식별 정보
        snapshot.put("questionId", question.getQuestionId());
        snapshot.put("questionNo", question.getQuestionNo());
        snapshot.put("questionType", question.getQuestionType());

        // 문제 및 지문 정보
        snapshot.put("questionText", question.getQuestionText());
        snapshot.put("passage", question.getPassage());
        snapshot.put("commonPassage", question.getCommonPassage());
        snapshot.put("choices", question.getChoices());

        // 학생 답안 및 풀이 정보
        snapshot.put("studentAnswer", question.getStudentAnswer());
        snapshot.put("studentSolution", question.getStudentSolution());

        // 인식 상태 정보
        snapshot.put("answerStatus", question.getAnswerStatus());
        snapshot.put("answerFailureType", question.getAnswerFailureType());
        snapshot.put("solutionStatus", question.getSolutionStatus());

        // 학습 단원 정보
        snapshot.put("unitName", question.getUnitName());

        // 최종 확인 여부
        snapshot.put("reviewed", question.getReviewed());

        // 별도 DB 컬럼이 없는 AI 분석 정보
        Map<String, Object> gradingMetadata = new HashMap<>();
        gradingMetadata.put("reasonType", aiResult.getReasonType());
        gradingMetadata.put("errorAnalysis", aiResult.getErrorAnalysis());
        gradingMetadata.put("failureReason", aiResult.getFailureReason());
        snapshot.put("gradingMetadata", gradingMetadata);
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "채점 문제 스냅샷 생성에 실패했습니다.", e);
        }
    }

    // ========================================
    // 23. AI 채점 실패 처리
    // ========================================
    @Transactional
    public void failGrading(GradingStartContextDto context) {
        // 23-1. 제출 정보 및 소유권 확인
        ProblemSubmission submission = findOwnedSubmission(context.getMemberId(), context.getSubmissionId());

        // 23-2. 채점 시도 조회
        GradingAttempt attempt = findGradingAttempt(context.getSubmissionId(), context.getAttemptId());

        // 23-3. 이미 종료된 채점은 상태 변경 금지
        if ("SUCCESS".equals(attempt.getStatus()) || "FAILED".equals(attempt.getStatus())) {
            return;
        }

        // 23-4. 진행 중인 채점인지 확인
        if (
            !"PROCESSING".equals(attempt.getStatus())
            || !"GRADING".equals(submission.getStatus())
            || !Objects.equals(
                attempt.getRequestKey(),
                context.getRequestKey()
            )
        ) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "채점 실패 처리를 진행할 수 없는 상태입니다.");
        }

        // 23-5. 기존 채점 결과 존재 여부 확인
        long resultCount = gradingResultRepository.countByAttempt_AttemptId(attempt.getAttemptId());
        if (resultCount > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "저장된 채점 결과의 상태 확인이 필요합니다.");
        }

        // 23-6. 채점 실패 상태 및 종료 시간 저장
        attempt.setStatus("FAILED");
        attempt.setFinishedAt(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));

        // 23-7. 재채점 요청 가능 상태로 복구
        submission.setStatus("CONFIRMED");
        
	    // ========================================
	    // AI 채점 실패 크레딧 전체 복구
	    // ========================================
	    gradingCreditService.refundCredits(context);

        // 23-8. 채점 실패 로그
        log.warn(
            "AI 채점 실패 처리 완료: "
            + "submissionId={}, attemptId={}",
            context.getSubmissionId(),
            context.getAttemptId()
        );
    }

    // ========================================
    // 24. 채점 시도 조회
    // ========================================
    private GradingAttempt findGradingAttempt(Long submissionId, Long attemptId) {
        return gradingAttemptRepository
            .findBySubmission_SubmissionIdAndAttemptId(
            submissionId,
            attemptId
        )
            .orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "채점 시도 정보가 존재하지 않습니다."
            )
        );
    }
}
