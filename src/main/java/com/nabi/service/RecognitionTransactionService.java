package com.nabi.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.recognition.AiRecognizedQuestionDto;
import com.nabi.dto.recognition.RecognitionFileResultDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmissionFile;
import com.nabi.entity.SubmittedQuestion;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmissionFileRepository;
import com.nabi.repository.SubmittedQuestionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecognitionTransactionService {

    private final RecognitionJobRepository recognitionJobRepository;

    private final ProblemSubmissionRepository problemSubmissionRepository;

    private final SubmissionFileRepository submissionFileRepository;

    private final SubmittedQuestionRepository submittedQuestionRepository;

    private final ObjectMapper objectMapper;


    // ========================================
    // 1. 인식 작업 시작
    // ========================================

    @Transactional
    public boolean startRecognition(Long jobId) {

        return recognitionJobRepository
                .startRecognition(jobId) == 1;
    }


    // ========================================
    // 2. 인식 결과 저장
    // ========================================

    @Transactional
    public void saveRecognitionResult(

        Long jobId,
        List<RecognitionFileResultDto> fileResults,
        int maxQuestions

    ) {

        // 2-1. 인식 작업 조회
        RecognitionJob job =
                recognitionJobRepository.findById(jobId)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "인식 작업이 존재하지 않습니다."
                        )
                    );


        // 2-2. 작업 상태 확인
        if (!"PROCESSING".equals(job.getStatus())) {

            throw new IllegalStateException(
                "인식 진행 중인 작업이 아닙니다."
            );
        }


        // 2-3. 제출 정보 조회
        ProblemSubmission submission =
                problemSubmissionRepository
                    .findById(job.getSubmissionId())
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "문제 제출 정보가 존재하지 않습니다."
                        )
                    );


        // 2-4. 기존 문항 중복 저장 방지
        if (
            submittedQuestionRepository
                .existsBySubmission_SubmissionId(
                    submission.getSubmissionId()
                )
        ) {

            throw new IllegalStateException(
                "이미 저장된 인식 결과가 존재합니다."
            );
        }


        // 2-5. 실제 인식 문항 수 확인
        long actualCount = fileResults.stream()
            .flatMap(result ->
                result.getRecognitionResult()
                      .getQuestions()
                      .stream()
            )
            .filter(question ->
                !"GROUP".equals(question.getQuestionType())
            )
            .count();

        if (actualCount < 1 || actualCount > maxQuestions) {

            throw new IllegalStateException(
                "인식 문항 수가 허용 범위를 벗어났습니다."
            );
        }


        // 2-6. 전체 문항 정렬 순서
        int sortNo = 1;


        // ========================================
        // 3. 파일별 인식 결과 저장
        // ========================================

        for (RecognitionFileResultDto fileResult
                : fileResults) {

            SubmissionFile file =
                    submissionFileRepository
                        .findBySubmission_SubmissionIdAndFileId(
                            submission.getSubmissionId(),
                            fileResult.getFileId()
                        )
                        .orElseThrow(() ->
                            new IllegalArgumentException(
                                "원본 파일이 존재하지 않습니다."
                            )
                        );


            // 파일 내부의 상위 문항 연결 정보
            Map<String, SubmittedQuestion> parentMap =
                    new HashMap<>();

            // 중복 문제 번호 검사
            Set<String> duplicateNos = new HashSet<>();

            Set<String> questionNos = new HashSet<>();

            List<AiRecognizedQuestionDto> questions =
                    fileResult.getRecognitionResult()
                              .getQuestions();


            // 동일한 파일에 중복 번호가 있는지 확인
            for (AiRecognizedQuestionDto question : questions) {

                if (!questionNos.add(question.getQuestionNo())) {

                    duplicateNos.add(question.getQuestionNo());
                }
            }


            for (AiRecognizedQuestionDto aiQuestion : questions) {

                SubmittedQuestion parentQuestion = null;


                // 3-1. 상위 문항 조회
                if (aiQuestion.getParentQuestionNo() != null) {

                    String parentNo =
                            aiQuestion.getParentQuestionNo();

                    if (duplicateNos.contains(parentNo)) {

                        throw new IllegalStateException(
                            "상위 문항 번호가 중복되어 연결할 수 없습니다."
                        );
                    }

                    parentQuestion = parentMap.get(parentNo);

                    if (parentQuestion == null) {

                        throw new IllegalStateException(
                            "연결할 상위 문항을 찾을 수 없습니다."
                        );
                    }
                }


                // 3-2. AI 인식 결과 Entity 변환
                SubmittedQuestion question =
                    SubmittedQuestion.builder()

                        .submission(submission)

                        .file(file)

                        .parentQuestion(parentQuestion)

                        .questionNo(
                            aiQuestion.getQuestionNo()
                        )

                        .sortNo(sortNo++)

                        .questionType(
                            aiQuestion.getQuestionType()
                        )

                        .passage(
                            aiQuestion.getPassage()
                        )

                        .questionText(
                            aiQuestion.getQuestionText()
                        )

                        .choices(
                            toJson(aiQuestion.getChoices())
                        )

                        .studentAnswer(
                            aiQuestion.getStudentAnswer()
                        )

                        .answerStatus(
                            aiQuestion.getAnswerStatus()
                        )

                        .answerFailureType(
                            aiQuestion.getAnswerFailureType()
                        )

                        .studentSolution(
                            aiQuestion.getStudentSolution()
                        )

                        .solutionStatus(
                            aiQuestion.getSolutionStatus()
                        )

                        .solutionFailureType(
                            aiQuestion.getSolutionFailureType()
                        )

                        .unitName(
                            aiQuestion.getUnitName()
                        )

                        .imageRegion(
                            toJson(aiQuestion.getImageRegion())
                        )

                        .recognitionConfidence(
                            aiQuestion.getRecognitionConfidence()
                        )

                        .recognitionRetryCount(0)

                        .needsReview(
                            Boolean.TRUE.equals(
                                aiQuestion.getNeedsReview()
                            )
                        )

                        .reviewReason(
                            aiQuestion.getReviewReason()
                        )

                        .build();


                // 3-3. 개별 문항 DB 저장
                SubmittedQuestion savedQuestion =
                        submittedQuestionRepository.save(
                            question
                        );


                // 3-4. 이후 하위 문항 연결을 위해 저장
                if (!duplicateNos.contains(
                        aiQuestion.getQuestionNo())) {

                    parentMap.put(
                        aiQuestion.getQuestionNo(),
                        savedQuestion
                    );
                }
            }
        }


        // ========================================
        // 4. 인식 작업 성공 처리
        // ========================================

        job.setStatus("SUCCESS");

        job.setErrorMessage(null);

        job.setFinishedAt(LocalDateTime.now());

        recognitionJobRepository.save(job);
    }


    // ========================================
    // 5. 인식 작업 실패 처리
    // ========================================

    @Transactional
    public void failRecognition(

        Long jobId,
        String errorMessage

    ) {

        RecognitionJob job =
                recognitionJobRepository.findById(jobId)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "인식 작업이 존재하지 않습니다."
                        )
                    );

        if (!"PROCESSING".equals(job.getStatus())) {
            return;
        }

        job.setStatus("FAILED");

        job.setErrorMessage(errorMessage);

        job.setFinishedAt(LocalDateTime.now());

        recognitionJobRepository.save(job);
    }


    // ========================================
    // 6. 객체를 JSON 문자열로 변환
    // ========================================

    private String toJson(Object value) {

        if (value == null) {

            return null;
        }

        try {

            return objectMapper.writeValueAsString(value);

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                "인식 결과 JSON 변환에 실패했습니다.",
                e
            );
        }
    }

}