
package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.grading.GradingQueryQuestionDto;
import com.nabi.dto.grading.GradingQueryResponseDto;
import com.nabi.dto.recognition.AiChoiceDto;

import com.nabi.entity.GradingAttempt;
import com.nabi.entity.GradingResult;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.SubmittedQuestion;
import com.nabi.entity.WrongNote;

import com.nabi.repository.GradingAttemptRepository;
import com.nabi.repository.GradingResultRepository;
import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.WrongNoteRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class GradingQueryServiceImpl implements GradingQueryService {

	private final WrongNoteRepository wrongNoteRepository;
    private final ProblemSubmissionRepository problemSubmissionRepository;
    private final GradingAttemptRepository gradingAttemptRepository;
    private final GradingResultRepository gradingResultRepository;
    private final ObjectMapper objectMapper;

    // ========================================
    // 1. 최종 채점 결과 조회
    // ========================================
    @Override
    @Transactional(readOnly = true)
    public GradingQueryResponseDto getGradingResult(
            Long memberId,
            Long submissionId
    ) {

        // 1-1. 제출 정보 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(memberId, submissionId);

        // 1-2. 최종 성공 채점 시도 조회
        GradingAttempt attempt = gradingAttemptRepository
                .findTopBySubmission_SubmissionIdAndStatusOrderByAttemptIdDesc(
                        submissionId, "SUCCESS"
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "완료된 채점 결과가 존재하지 않습니다."
                ));

        // 1-3. 문항별 채점 결과 조회
        List<GradingResult> results = gradingResultRepository
                .findByAttempt_AttemptIdOrderByQuestion_SortNoAsc(
                        attempt.getAttemptId()
                );

        if (results.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "저장된 문항별 채점 결과가 존재하지 않습니다."
            );
        }

        // 1-4. 결과 집계 및 공개용 DTO 변환
        int correctCount = 0;
        int incorrectCount = 0;
        int ungradableCount = 0;

        List<GradingQueryQuestionDto> questions = new ArrayList<>();

        for (GradingResult result : results) {

            if ("SUCCESS".equals(result.getStatus())) {

                if (Boolean.TRUE.equals(result.getIsCorrect())) {
                    correctCount++;
                } else if (Boolean.FALSE.equals(result.getIsCorrect())) {
                    incorrectCount++;
                } else {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "정상 채점 문항의 정오답 정보가 누락되었습니다."
                    );
                }

            } else if ("UNGRADABLE".equals(result.getStatus())) {

                ungradableCount++;

            } else {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "올바르지 않은 채점 결과 상태입니다."
                );
            }

            questions.add(buildQuestionDto(result, memberId));
        }

        // 1-5. 정상 채점 문항 수
        int gradedCount = correctCount + incorrectCount;

        // 1-6. 정답률 계산
        BigDecimal accuracy =
                calculateAccuracy(correctCount, gradedCount);

        // 1-7. 채점 소요 시간 계산
        Long elapsedSeconds = calculateElapsedSeconds(
                attempt.getStartedAt(),
                attempt.getFinishedAt()
        );

        log.info(
                "채점 결과 조회: submissionId={}, attemptId={}, questionCount={}",
                submissionId,
                attempt.getAttemptId(),
                questions.size()
        );

        // 1-8. 최종 응답 반환
        return GradingQueryResponseDto.builder()
                .submissionId(submissionId)
                .attemptId(attempt.getAttemptId())
                .studyId(
                        submission.getStudy() == null
                                ? null
                                : submission.getStudy().getStudyId()
                )
                .subjectCode(
                        submission.getSubjectCode() == null
                                ? null
                                : submission.getSubjectCode().getSubjectCode()
                )
                .learningType(submission.getLearningType())
                .inputType(submission.getInputType())
                .success(true)
                .status(attempt.getStatus())
                .questionCount(results.size())
                .gradedCount(gradedCount)
                .correctCount(correctCount)
                .incorrectCount(incorrectCount)
                .ungradableCount(ungradableCount)
                .accuracy(accuracy)
                .startedAt(attempt.getStartedAt())
                .finishedAt(attempt.getFinishedAt())
                .elapsedSeconds(elapsedSeconds)
                .questions(questions)
                .message("채점 결과를 조회했습니다.")
                .build();
    }
    
	 // ========================================
	 // 풀이내역 문항 상세 조회
	 // ========================================
	 @Override
	 @Transactional(readOnly = true)
	 public GradingQueryQuestionDto getHistoryQuestion(
	         Long memberId,
	         Long resultId
	 ) {
	
	     // 1. 회원 인증 확인
	     if (memberId == null) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.UNAUTHORIZED,
	                 "회원 인증이 필요합니다."
	         );
	     }
	
	     // 2. 채점 결과 ID 검증
	     if (resultId == null || resultId <= 0) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.BAD_REQUEST,
	                 "채점 결과 ID가 올바르지 않습니다."
	         );
	     }
	
	     // 3. 해당 문항의 채점 결과 조회
	     GradingResult result = gradingResultRepository
	             .findById(resultId)
	             .orElseThrow(() ->
	                     new ResponseStatusException(
	                             HttpStatus.NOT_FOUND,
	                             "채점 결과가 존재하지 않습니다."
	                     )
	             );
	
	     // 4. 채점 시도 및 제출 정보 확인
	     GradingAttempt attempt = result.getAttempt();
	
	     if (attempt == null
	             || attempt.getSubmission() == null) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.NOT_FOUND,
	                 "채점 결과가 존재하지 않습니다."
	         );
	     }
	
	     // 5. 회원 소유권 확인
	     ProblemSubmission submission =
	             findOwnedSubmission(
	                     memberId,
	                     attempt.getSubmission()
	                             .getSubmissionId()
	             );
	
	     // 6. 정상 채점 완료 상태 확인
	     if (!"SUCCESS".equals(attempt.getStatus())
	             || !"SUCCESS".equals(result.getStatus())
	             || result.getIsCorrect() == null
	             || attempt.getFinishedAt() == null) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.NOT_FOUND,
	                 "완료된 채점 결과가 존재하지 않습니다."
	         );
	     }
	
	     // 7. 제출 문항 연결 확인
	     SubmittedQuestion question = result.getQuestion();
	
	     if (question == null
	             || question.getSubmission() == null
	             || !Objects.equals(
	                     question.getSubmission().getSubmissionId(),
	                     submission.getSubmissionId()
	             )) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.NOT_FOUND,
	                 "채점 대상 문항이 존재하지 않습니다."
	         );
	     }
	
	     // 8. 조회 로그
	     log.info(
	             "풀이내역 문항 상세 조회: memberId={}, resultId={}",
	             memberId,
	             resultId
	     );
	
	     // 9. 기존 학생 공개용 DTO 반환
	     return buildQuestionDto(result, memberId);
	 }

    // ========================================
    // 2. 제출 정보 및 회원 소유권 확인
    // ========================================
    private ProblemSubmission findOwnedSubmission(
            Long memberId,
            Long submissionId
    ) {

        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }

        if (submissionId == null || submissionId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "제출 ID가 올바르지 않습니다."
            );
        }

        ProblemSubmission submission = problemSubmissionRepository
                .findById(submissionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "문제 제출 정보가 존재하지 않습니다."
                ));

        if (submission.getMember() == null
                || !Objects.equals(
                        submission.getMember().getMemberId(), memberId
                )) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "문제 제출 정보가 존재하지 않습니다."
            );
        }

        return submission;
    }

    // ========================================
    // 3. 학생 공개용 문항 DTO 변환
    // ========================================
    private GradingQueryQuestionDto buildQuestionDto(
    		GradingResult result,
            Long memberId
    ) {

        // 3-1. 채점 대상 문항 확인
        SubmittedQuestion question = result.getQuestion();

        if (question == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "채점 대상 문항이 존재하지 않습니다."
            );
        }

        // 3-2. 채점 당시 문제 스냅샷 조회
        JsonNode snapshot = parseSnapshot(
                result.getQuestionSnapshot()
        );

        // 3-3. 객관식 보기 변환
        List<AiChoiceDto> choices = parseChoices(
                snapshot.get("choices")
        );

        // 3-4. 정상 채점 여부 확인
        boolean gradingSuccess =
                "SUCCESS".equals(result.getStatus());

        // 3-5. 오답 여부 확인
        boolean incorrect =
                gradingSuccess
                && Boolean.FALSE.equals(result.getIsCorrect());

        // 3-6. 정상 채점 완료 문항의 정답 및 해설 공개
        boolean answerVisible = gradingSuccess;

        // 3-7. 연결된 오답노트 조회
        WrongNote wrongNote = null;

        if (incorrect) {

            wrongNote = wrongNoteRepository
                    .findByGradingResult_ResultId(
                            result.getResultId()
                    )
                    .filter(note ->
                            note.getMember() != null
                            && Objects.equals(
                                    note.getMember().getMemberId(),
                                    memberId
                            )
                    )
                    .orElse(null);
        }

        // 3-8. 실제 재풀이 횟수 확인
        int retryCount = 0;

        if (wrongNote != null
                && wrongNote.getRetryCount() != null) {

            retryCount = Math.max(
                    0,
                    wrongNote.getRetryCount()
            );
        }

        // 3-9. 오답 해결 여부 확인
        boolean resolved =
                wrongNote != null
                && "RESOLVED".equals(wrongNote.getStatus());
        
        // 3-9-1. 재풀이 가능 여부 확인
        boolean canRetry =
                incorrect
                && wrongNote != null
                && !resolved
                && "ACTIVE".equals(wrongNote.getStatus());

        // 3-10. 학생 공개용 DTO 생성
        return GradingQueryQuestionDto.builder()

                .resultId(result.getResultId())
                .questionId(question.getQuestionId())
                .questionNo(getText(snapshot, "questionNo"))
                .sortNo(question.getSortNo())
                .questionType(getText(snapshot, "questionType"))

                .questionText(getText(snapshot, "questionText"))
                .passage(getText(snapshot, "passage"))
                .commonPassage(getText(snapshot, "commonPassage"))

                .choices(choices)

                // 최초 학생 답안 및 풀이
                .studentAnswer(result.getStudentAnswer())
                .studentSolution(
                        getText(snapshot, "studentSolution")
                )

                // 최초 채점 결과 유지
                .isCorrect(result.getIsCorrect())
                .score(result.getScore())
                .status(result.getStatus())
                .unitName(result.getUnitName())

                // 정답 및 해설 즉시 공개
                .correctAnswer(
                        answerVisible
                                ? result.getCorrectAnswer()
                                : null
                )
                .explanation(
                        answerVisible
                                ? result.getExplanation()
                                : null
                )
                .answerVisible(answerVisible)

                // 오답노트 연동 정보
                .wrongNoteId(
                        wrongNote == null
                                ? null
                                : wrongNote.getWrongNoteId()
                )
                .resolved(resolved)

                // 최초 오답 원인 및 분석
                .reasonType(
                        wrongNote == null
                                ? null
                                : wrongNote.getReasonType()
                )
                .errorAnalysis(
                        wrongNote == null
                                ? null
                                : wrongNote.getErrorAnalysis()
                )

                // 재풀이 가능 여부
                .canRetry(canRetry)

                // 실제 재풀이 횟수 반환
                .latestRetryAnswer(wrongNote != null && retryCount > 0
                        && wrongNote.getQuestionSnapshot() != null
                        ? parseSnapshot(wrongNote.getQuestionSnapshot()).path("latestRetryAnswer").asText(null)
                        : null)
                .retryCount(retryCount)
                .maxRetryCount(null)

                .build();
    }

    // ========================================
    // 4. 문제 스냅샷 JSON 변환
    // ========================================
    private JsonNode parseSnapshot(String snapshot) {

        if (snapshot == null || snapshot.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "채점 문제 스냅샷이 존재하지 않습니다."
            );
        }

        try {

            JsonNode node = objectMapper.readTree(snapshot);

            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException(
                        "올바르지 않은 스냅샷 구조입니다."
                );
            }

            return node;

        } catch (Exception e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "채점 문제 정보를 변환하지 못했습니다.",
                    e
            );
        }
    }

    // ========================================
    // 5. 객관식 보기 JSON 변환
    // ========================================
    private List<AiChoiceDto> parseChoices(JsonNode choicesNode) {

        if (choicesNode == null || choicesNode.isNull()) {
            return new ArrayList<>();
        }

        try {

            if (!choicesNode.isArray()) {
                throw new IllegalArgumentException(
                        "객관식 보기 데이터가 배열이 아닙니다."
                );
            }

            return objectMapper.convertValue(
                    choicesNode,
                    new TypeReference<List<AiChoiceDto>>() {}
            );

        } catch (Exception e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "객관식 보기 정보를 변환하지 못했습니다.",
                    e
            );
        }
    }

    // ========================================
    // 6. JSON 문자열 필드 조회
    // ========================================
    private String getText(JsonNode node, String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null || value.isNull()) {
            return null;
        }

        return value.asText();
    }

    // ========================================
    // 7. 정답률 계산
    // ========================================
    private BigDecimal calculateAccuracy(
            int correctCount,
            int gradedCount
    ) {

        if (gradedCount == 0) {
            return null;
        }

        return BigDecimal.valueOf(correctCount)
                .multiply(BigDecimal.valueOf(100))
                .divide(
                        BigDecimal.valueOf(gradedCount),
                        2,
                        RoundingMode.HALF_UP
                );
    }

    // ========================================
    // 8. 채점 소요 시간 계산
    // ========================================
    private Long calculateElapsedSeconds(
            LocalDateTime startedAt,
            LocalDateTime finishedAt
    ) {

        if (startedAt == null || finishedAt == null) {
            return null;
        }

        return Math.max(
                0L,
                Duration.between(startedAt, finishedAt).getSeconds()
        );
    }

}
