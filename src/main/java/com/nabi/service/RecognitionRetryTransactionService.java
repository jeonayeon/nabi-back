
package com.nabi.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.AiRecognitionResponseDto;
import com.nabi.dto.recognition.RecognitionRetryContextDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmittedQuestion;
import com.nabi.entity.SubmissionFile;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmittedQuestionRepository;
import com.nabi.repository.SubmissionFileRepository;

import com.nabi.util.RecognitionRetryPolicy;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecognitionRetryTransactionService {

    private final ProblemSubmissionRepository
            problemSubmissionRepository;

    private final RecognitionJobRepository
            recognitionJobRepository;

    private final SubmittedQuestionRepository
            submittedQuestionRepository;

    private final SubmissionFileRepository
            submissionFileRepository;

    private final ObjectMapper objectMapper;


    private static final int MAX_RETRY_COUNT = RecognitionRetryPolicy.MAX_RETRY_COUNT;


    // ========================================
    // 1. 재검사 시작
    // ========================================

    @Transactional
    public RecognitionRetryContextDto startRetry(

        Long memberId,
        Long submissionId,
        Long questionId

    ) {

        // 1-1. 제출 정보 및 소유권 검증
        ProblemSubmission submission =
                findOwnedSubmission(
                    memberId,
                    submissionId
                );


        // 1-2. 제출 및 인식 상태 검증
        validateSubmission(submission);


        // 1-3. 재검사 대상 문항 조회
        SubmittedQuestion question =
                findQuestion(
                    submissionId,
                    questionId
                );


        // 1-4. 재검사 가능 여부 검증
        validateRetryTarget(question);


        // 1-5. 원본 파일 ID 조회
        Long fileId = question.toDto().getFileId();


        // 1-6. 원본 파일 정보 조회
        SubmissionFile file =
                submissionFileRepository
                    .findById(fileId)
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "원본 파일 정보가 존재하지 않습니다."
                        )
                    );


        // 1-7. 원본 파일 소유권 확인
        if (
            file.getSubmission() == null

            || !Objects.equals(
                file.getSubmission().getSubmissionId(),
                submissionId
            )

            || file.getMember() == null

            || !Objects.equals(
                file.getMember().getMemberId(),
                memberId
            )
        ) {

            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "원본 파일 정보가 존재하지 않습니다."
            );
        }


        // 1-8. 과목 코드 조회
        if (submission.getSubjectCode() == null) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "과목 정보가 존재하지 않습니다."
            );
        }

        String subjectCode =
                submission.getSubjectCode()
                          .getSubjectCode();


        // 1-9. 기존 문항 정보 생성
        Map<String, Object> previousQuestion =
                buildPreviousQuestion(question);


        // 1-10. 현재 재검사 시작 시간
        LocalDateTime startedAt =
                LocalDateTime.now()
                    .truncatedTo(ChronoUnit.MICROS);


        // 1-11. 트랜잭션 외부 전달용 데이터 생성
        RecognitionRetryContextDto context =
                RecognitionRetryContextDto.builder()

                    .memberId(memberId)

                    .submissionId(submissionId)

                    .questionId(questionId)

                    .fileId(fileId)

                    .storageKey(file.getStorageKey())

                    .mimeType(file.getMimeType())

                    .subjectCode(subjectCode)

                    .questionNo(question.getQuestionNo())

                    .retryCount(
                        question.getRecognitionRetryCount() + 1
                    )

                    .startedAt(startedAt)

                    .previousQuestion(previousQuestion)

                    .build();


        // 1-12. 재검사 횟수 증가 및 진행 상태 설정
        int updated =
                submittedQuestionRepository
                    .startRecognitionRetry(

                        submissionId,

                        questionId,

                        startedAt

                    );


        // 1-13. 조건부 UPDATE 결과 확인
        if (updated != 1) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "현재 문항은 재검사를 진행할 수 없습니다."
            );
        }


        // 1-14. AI 호출에 필요한 데이터 반환
        return context;
    }


    // ========================================
    // 2. 재검사 완료 및 결과 저장
    // ========================================

    @Transactional
    public SubmittedQuestionDto completeRetry(

        RecognitionRetryContextDto context,

        AiRecognitionResponseDto aiResult

    ) {

        // 2-1. 제출 정보 잠금 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(

                    context.getMemberId(),

                    context.getSubmissionId()

                );


        // 2-2. 제출 상태 검증
        validateSubmission(submission);


        // 2-3. 기존 문항 조회
        SubmittedQuestion question =
                findQuestion(

                    context.getSubmissionId(),

                    context.getQuestionId()

                );


        // 2-4. 현재 재검사 요청인지 확인
        validateRetryContext(
            context,
            question
        );


        // 2-5. AI 재검사 결과 확인
        if (
            aiResult == null

            || !Boolean.TRUE.equals(aiResult.getSuccess())

            || aiResult.getQuestions() == null

            || aiResult.getQuestions().size() != 1
        ) {

            throw new IllegalStateException(
                "AI 재검사 결과가 올바르지 않습니다."
            );
        }


        var recognized =
                aiResult.getQuestions().get(0);


        // 2-6. 재검사 대상 문항 일치 여부 확인
        if (
            recognized == null

            || "GROUP".equals(
                recognized.getQuestionType()
            )

            || !Objects.equals(
                question.getQuestionNo(),
                recognized.getQuestionNo()
            )
        ) {

            throw new IllegalStateException(
                "재검사 대상 문항이 일치하지 않습니다."
            );
        }


        // 2-7. 사용자 직접 수정 여부 확인
        boolean manuallyEdited =
                Boolean.TRUE.equals(
                    question.getRecognitionManualEdited()
                );


        boolean hasConflict = false;


        // ========================================
        // 3. AI 인식 결과 반영
        // ========================================

        if (!manuallyEdited) {

            // AI 인식 문항 정보 갱신
            question.setQuestionType(
                recognized.getQuestionType()
            );

            question.setQuestionText(
                recognized.getQuestionText()
            );

            question.setPassage(
                recognized.getPassage()
            );

            question.setChoices(
                toJson(recognized.getChoices())
            );


            // 학생 답안 정보 갱신
            question.setStudentAnswer(
                recognized.getStudentAnswer()
            );

            question.setAnswerStatus(
                recognized.getAnswerStatus()
            );

            question.setAnswerFailureType(
                recognized.getAnswerFailureType()
            );


            // 수학 풀이 과정 갱신
            if ("MATH".equals(context.getSubjectCode())) {

                question.setStudentSolution(
                    recognized.getStudentSolution()
                );

                question.setSolutionStatus(
                    recognized.getSolutionStatus()
                );

                question.setSolutionFailureType(
                    recognized.getSolutionFailureType()
                );

            }

        } else {

            // ========================================
            // 4. 사용자 직접 수정 데이터 보호
            // ========================================

            // 기존 문제 및 보기 내용과 AI 결과 비교
            hasConflict =

                !Objects.equals(
                    question.getQuestionType(),
                    recognized.getQuestionType()
                )

                || !Objects.equals(
                    question.getQuestionText(),
                    recognized.getQuestionText()
                )

                || !Objects.equals(
                    question.getPassage(),
                    recognized.getPassage()
                )

                || !Objects.equals(
                    parseJson(question.getChoices()),
                    objectMapper.valueToTree(
                        recognized.getChoices()
                    )
                );


            // 기존 답안과 AI 재인식 답안 비교
            if (Objects.equals(

                question.getStudentAnswer(),

                recognized.getStudentAnswer()

            )) {

                // 답안 내용이 동일한 경우 상태만 갱신
                question.setAnswerStatus(
                    recognized.getAnswerStatus()
                );

                question.setAnswerFailureType(
                    recognized.getAnswerFailureType()
                );

            } else {

                // 기존 사용자 답안 유지
                hasConflict = true;
            }


            // 수학 풀이 과정 비교
            if ("MATH".equals(context.getSubjectCode())) {

                if (Objects.equals(

                    question.getStudentSolution(),

                    recognized.getStudentSolution()

                )) {

                    question.setSolutionStatus(
                        recognized.getSolutionStatus()
                    );

                    question.setSolutionFailureType(
                        recognized.getSolutionFailureType()
                    );

                } else {

                    // 기존 사용자 풀이 유지
                    hasConflict = true;
                }
            }
        }


        // ========================================
        // 5. 확인 필요 상태 갱신
        // ========================================

        boolean needsReview =

                hasConflict

                || Boolean.TRUE.equals(
                    recognized.getNeedsReview()
                );


        question.setNeedsReview(needsReview);


        if (hasConflict) {

            question.setReviewReason(
                "기존 수정 내용과 AI 재검사 결과가 달라 확인이 필요합니다."
            );

        } else if (needsReview) {

            question.setReviewReason(
                recognized.getReviewReason()
            );

        } else {

            question.setReviewReason(null);
        }


        // AI 인식 신뢰도 갱신
        if (!hasConflict) {

            question.setRecognitionConfidence(
                recognized.getRecognitionConfidence()
            );
        }


        // 재검사 결과 저장
        submittedQuestionRepository.saveAndFlush(
            question
        );


        // ========================================
        // 6. 재검사 진행 상태 해제
        // ========================================

        int finished =
                submittedQuestionRepository
                    .finishRecognitionRetry(

                        context.getSubmissionId(),

                        context.getQuestionId(),

                        context.getStartedAt()

                    );


        if (finished != 1) {

            throw new IllegalStateException(
                "재검사 진행 상태를 종료하지 못했습니다."
            );
        }



	     // 최신 문항 정보 재조회
	     SubmittedQuestionDto response =
	             findQuestion(
	
	                 context.getSubmissionId(),
	
	                 context.getQuestionId()
	
	             ).toDto();
	
	
	     // 추가 AI 재검사 가능 여부 계산
	     response.setCanRetryRecognition(
	
	         RecognitionRetryPolicy.canRetry(
	
	             submission,
	
	             response,
	
	             "SUCCESS"
	
	         )
	
	     );
	
	
	     return response;

    }


    // ========================================
    // 7. 재검사 실패 처리
    // ========================================

    @Transactional
    public void failRetry(
        RecognitionRetryContextDto context
    ) {

        // 동일한 제출 정보 잠금 방식 사용
        findOwnedSubmission(

            context.getMemberId(),

            context.getSubmissionId()

        );


        // 기존 인식 결과는 수정하지 않고
        // 해당 재검사 요청의 진행 상태만 해제
        submittedQuestionRepository
            .finishRecognitionRetry(

                context.getSubmissionId(),

                context.getQuestionId(),

                context.getStartedAt()

            );
    }


    // ========================================
    // 8. 제출 정보 및 소유권 검증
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


        ProblemSubmission submission =
                problemSubmissionRepository
                    .findByIdForUpdate(submissionId)
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "문제 제출 정보가 존재하지 않습니다."
                        )
                    );


        if (
            submission.getMember() == null

            || !Objects.equals(
                submission.getMember().getMemberId(),
                memberId
            )
        ) {

            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "문제 제출 정보가 존재하지 않습니다."
            );
        }

        return submission;
    }


    // ========================================
    // 9. 제출 및 인식 작업 상태 검증
    // ========================================

    private void validateSubmission(
        ProblemSubmission submission
    ) {

        if (
            !"DRAFT".equals(submission.getStatus())

            || submission.getConfirmedAt() != null
        ) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "현재 제출 상태에서는 재검사할 수 없습니다."
            );
        }


        // 직접 입력 문항은 재검사 대상 제외
        if ("TEXT".equals(submission.getInputType())) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "직접 입력한 문항은 AI 재검사 대상이 아닙니다."
            );
        }


        RecognitionJob job =
                recognitionJobRepository
                    .findTopBySubmissionIdOrderByJobIdDesc(
                        submission.getSubmissionId()
                    )
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "인식 작업이 존재하지 않습니다."
                        )
                    );


        if (!"SUCCESS".equals(job.getStatus())) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "최초 인식이 완료되지 않았습니다."
            );
        }
    }


    // ========================================
    // 10. 문항 조회
    // ========================================

    private SubmittedQuestion findQuestion(

        Long submissionId,

        Long questionId

    ) {

        return submittedQuestionRepository
            .findBySubmission_SubmissionIdAndQuestionId(

                submissionId,

                questionId

            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "재검사 대상 문항이 존재하지 않습니다."
                )
            );
    }


    // ========================================
    // 11. 재검사 대상 문항 검증
    // ========================================

    private void validateRetryTarget(
        SubmittedQuestion question
    ) {

        if ("GROUP".equals(question.getQuestionType())) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "공통 지문은 재검사 대상이 아닙니다."
            );
        }


        if (question.toDto().getFileId() == null) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "재검사할 원본 파일이 없습니다."
            );
        }


        if (question.getReviewedAt() != null) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "이미 확인이 완료된 문항입니다."
            );
        }


        if (!Boolean.TRUE.equals(
            question.getNeedsReview()
        )) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "재검사가 필요한 문항이 아닙니다."
            );
        }


        if (Boolean.TRUE.equals(
            question.getRecognitionRetryInProgress()
        )) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "이미 재검사가 진행 중입니다."
            );
        }


        if (
            question.getRecognitionRetryCount() == null

            || question.getRecognitionRetryCount()
                >= MAX_RETRY_COUNT
        ) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "재검사 가능 횟수를 모두 사용했습니다."
            );
        }
    }


    // ========================================
    // 12. 재검사 요청 일치 여부 검증
    // ========================================

    private void validateRetryContext(

        RecognitionRetryContextDto context,

        SubmittedQuestion question

    ) {

        if (

            !Boolean.TRUE.equals(
                question.getRecognitionRetryInProgress()
            )

            || !Objects.equals(
                question.getRecognitionRetryStartedAt(),
                context.getStartedAt()
            )

            || !Objects.equals(
                question.getRecognitionRetryCount(),
                context.getRetryCount()
            )

            || question.getReviewedAt() != null

        ) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "현재 진행 중인 재검사 요청과 일치하지 않습니다."
            );
        }
    }


    // ========================================
    // 13. 기존 문항 정보 생성
    // ========================================

    private Map<String, Object> buildPreviousQuestion(
        SubmittedQuestion question
    ) {

        Map<String, Object> data =
                new LinkedHashMap<>();


        data.put(
            "questionNo",
            question.getQuestionNo()
        );

        data.put(
            "questionType",
            question.getQuestionType()
        );

        data.put(
            "questionText",
            question.getQuestionText()
        );

        data.put(
            "passage",
            question.getPassage()
        );

        data.put(
            "choices",
            parseJson(question.getChoices())
        );

        data.put(
            "studentAnswer",
            question.getStudentAnswer()
        );

        data.put(
            "answerStatus",
            question.getAnswerStatus()
        );

        data.put(
            "answerFailureType",
            question.getAnswerFailureType()
        );

        data.put(
            "studentSolution",
            question.getStudentSolution()
        );

        data.put(
            "solutionStatus",
            question.getSolutionStatus()
        );

        data.put(
            "solutionFailureType",
            question.getSolutionFailureType()
        );

        data.put(
            "imageRegion",
            parseJson(question.getImageRegion())
        );

        data.put(
            "unitName",
            question.getUnitName()
        );

        data.put(
            "needsReview",
            question.getNeedsReview()
        );

        data.put(
            "reviewReason",
            question.getReviewReason()
        );


        // AiRecognitionClient의 페이지 검증을 위해
        // imageRegion을 일반 Map 객체로 변환
        JsonNode region =
                parseJson(question.getImageRegion());

        if (region != null && region.isObject()) {

            data.put(
                "imageRegion",
                objectMapper.convertValue(
                    region,
                    Map.class
                )
            );

        } else {

            data.put("imageRegion", null);
        }

        return data;
    }


    // ========================================
    // 14. JSON 문자열 파싱
    // ========================================

    private JsonNode parseJson(String value) {

        if (
            value == null
            || value.isBlank()
        ) {

            return objectMapper.getNodeFactory()
                               .nullNode();
        }

        try {

            return objectMapper.readTree(value);

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                "기존 문항의 JSON 정보를 읽을 수 없습니다.",
                e
            );
        }
    }


    // ========================================
    // 15. 객체를 JSON 문자열로 변환
    // ========================================

    private String toJson(Object value) {

        if (value == null) {

            return null;
        }

        try {

            return objectMapper.writeValueAsString(
                value
            );

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                "AI 재검사 결과를 JSON으로 변환하지 못했습니다.",
                e
            );
        }
    }

}
