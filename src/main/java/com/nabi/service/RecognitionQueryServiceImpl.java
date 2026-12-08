package com.nabi.service;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.core.io.Resource;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.SubmittedQuestionDto;

import com.nabi.dto.recognition.RecognitionStatusDto;
import com.nabi.dto.recognition.RecognitionResultDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmissionFile;
import com.nabi.entity.SubmittedQuestion;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmissionFileRepository;
import com.nabi.repository.SubmittedQuestionRepository;

import com.nabi.util.FileStorageUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecognitionQueryServiceImpl
        implements RecognitionQueryService {

    private final ProblemSubmissionRepository problemSubmissionRepository;

    private final RecognitionJobRepository recognitionJobRepository;

    private final SubmittedQuestionRepository submittedQuestionRepository;

    private final SubmissionFileRepository submissionFileRepository;

    private final FileStorageUtil fileStorageUtil;


    // ========================================
    // 1. 인식 작업 상태 조회
    // ========================================

    @Override
    public RecognitionStatusDto getRecognitionStatus(

        Long memberId,
        Long submissionId

    ) {

        // 1-1. 제출 정보 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(
                    memberId,
                    submissionId
                );


        // 1-2. 인식 작업 조회
        RecognitionJob job =
                findLatestRecognitionJob(submission);


        // 1-3. 현재 인식 상태 확인
        String status = resolveStatus(
            submission,
            job
        );


        // 1-4. 인식 문항 목록 조회
        List<SubmittedQuestion> questions =
                Collections.emptyList();

        if (
            "SUCCESS".equals(status)
            || "NOT_REQUIRED".equals(status)
        ) {

            questions = findQuestions(submissionId);
        }


        // 1-5. 응답 DTO 생성
        return RecognitionStatusDto.builder()

            .submissionId(submissionId)

            .jobId(
                job != null
                    ? job.getJobId()
                    : null
            )

            .status(status)

            .questionCount(
                countQuestions(questions)
            )

            .reviewCount(
                countReviewQuestions(questions)
            )

            .errorMessage(
                "FAILED".equals(status)
                    ? "문제 인식에 실패했습니다."
                    : null
            )

            .createdAt(
                job != null
                    ? job.getCreatedAt()
                    : submission.getCreatedAt()
            )

            .finishedAt(
                job != null
                    ? job.getFinishedAt()
                    : null
            )

            .build();
    }


    // ========================================
    // 2. 인식 결과 조회
    // ========================================

    @Override
    public RecognitionResultDto getRecognitionResult(

        Long memberId,
        Long submissionId

    ) {

        // 2-1. 제출 정보 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(
                    memberId,
                    submissionId
                );


        // 2-2. 인식 작업 조회
        RecognitionJob job =
                findLatestRecognitionJob(submission);


        // 2-3. 현재 인식 상태 확인
        String status = resolveStatus(
            submission,
            job
        );


        // 2-4. 인식 완료 여부 확인
        if (
            !"SUCCESS".equals(status)
            && !"NOT_REQUIRED".equals(status)
        ) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "아직 조회 가능한 인식 결과가 없습니다."
            );
        }


        // 2-5. 인식 문항 목록 조회
        List<SubmittedQuestion> questions =
                findQuestions(submissionId);


        // 2-6. Entity -> DTO 변환
        List<SubmittedQuestionDto> questionDtos =
                questions.stream()
                    .map(SubmittedQuestion::toDto)
                    .collect(Collectors.toList());


        // 2-7. 최종 인식 결과 반환
        return RecognitionResultDto.builder()

            .submissionId(submissionId)

            .jobId(
                job != null
                    ? job.getJobId()
                    : null
            )

            .status(status)

            .subjectCode(
                submission.getSubjectCode() != null
                    ? submission.getSubjectCode()
                                .getSubjectCode()
                    : null
            )

            .inputType(
                submission.getInputType()
            )

            .learningType(
                submission.getLearningType()
            )

            .studyId(
                submission.getStudy() != null
                    ? submission.getStudy().getStudyId()
                    : null
            )

            .questionCount(
                countQuestions(questions)
            )

            .reviewCount(
                countReviewQuestions(questions)
            )

            .questions(questionDtos)

            .build();
    }


    // ========================================
    // 3. 원본 파일 조회
    // ========================================

    @Override
    public ResponseEntity<Resource> getOriginalFile(

        Long memberId,
        Long fileId

    ) {

        // 3-1. 원본 파일 정보 조회
        SubmissionFile file =
                submissionFileRepository.findById(fileId)
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "원본 파일이 존재하지 않습니다."
                        )
                    );


        // 3-2. 제출 정보 소유권 검증
        findOwnedSubmission(
            memberId,
            file.getSubmission().getSubmissionId()
        );


        // 3-3. 파일 회원 정보 추가 검증
        if (
            file.getMember() == null
            || !Objects.equals(
                file.getMember().getMemberId(),
                memberId
            )
        ) {

            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "원본 파일이 존재하지 않습니다."
            );
        }


        // 3-4. 허용 파일 유형 확인
        String mimeType = file.getMimeType();

        if (
            !"image/jpeg".equals(mimeType)
            && !"image/png".equals(mimeType)
            && !"application/pdf".equals(mimeType)
        ) {

            throw new ResponseStatusException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "지원하지 않는 파일 유형입니다."
            );
        }


        try {

            // 3-5. 실제 저장 파일 조회
            Resource resource =
                    fileStorageUtil.loadFile(
                        file.getStorageKey()
                    );


            // 3-6. 파일 존재 및 접근 가능 여부
            if (
                !resource.exists()
                || !resource.isReadable()
            ) {

                throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "저장된 원본 파일을 찾을 수 없습니다."
                );
            }


            // 3-7. 원본 파일 응답
            return ResponseEntity.ok()

                .contentType(
                    MediaType.parseMediaType(mimeType)
                )

                .contentLength(
                    resource.contentLength()
                )

                .header(
                    "Content-Disposition",
                    "inline"
                )

                .header(
                    "Cache-Control",
                    "private, no-store"
                )

                .header(
                    "X-Content-Type-Options",
                    "nosniff"
                )

                .body(resource);


        } catch (IOException e) {

            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "저장된 원본 파일을 읽을 수 없습니다."
            );
        }
    }


    // ========================================
    // 4. 제출 정보 및 회원 소유권 검증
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
                    .findById(submissionId)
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
    // 5. 최근 인식 작업 조회
    // ========================================

    private RecognitionJob findLatestRecognitionJob(

        ProblemSubmission submission

    ) {

        // 직접 입력 방식은 OCR 작업 없음
        if ("TEXT".equals(submission.getInputType())) {

            return null;
        }

        return recognitionJobRepository
            .findTopBySubmissionIdOrderByJobIdDesc(
                submission.getSubmissionId()
            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "인식 작업이 존재하지 않습니다."
                )
            );
    }


    // ========================================
    // 6. 인식 상태 반환
    // ========================================

    private String resolveStatus(

        ProblemSubmission submission,
        RecognitionJob job

    ) {

        if ("TEXT".equals(submission.getInputType())) {

            return "NOT_REQUIRED";
        }

        return job.getStatus();
    }


    // ========================================
    // 7. 인식 문항 목록 조회
    // ========================================

    private List<SubmittedQuestion> findQuestions(

        Long submissionId

    ) {

        return submittedQuestionRepository
            .findBySubmission_SubmissionIdOrderBySortNoAsc(
                submissionId
            );
    }


    // ========================================
    // 8. 실제 인식 문항 수 계산
    // ========================================

    private int countQuestions(

        List<SubmittedQuestion> questions

    ) {

        return (int) questions.stream()

            .filter(question ->
                !"GROUP".equals(
                    question.getQuestionType()
                )
            )

            .count();
    }


    // ========================================
    // 9. 확인 필요 문항 수 계산
    // ========================================

    private int countReviewQuestions(

        List<SubmittedQuestion> questions

    ) {

        return (int) questions.stream()

            .filter(question ->
                !"GROUP".equals(
                    question.getQuestionType()
                )
            )

            .filter(question ->
                Boolean.TRUE.equals(
                    question.getNeedsReview()
                )
            )

            .count();
    }

}