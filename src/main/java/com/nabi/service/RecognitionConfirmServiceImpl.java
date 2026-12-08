
package com.nabi.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.recognition.RecognitionConfirmRequestDto;
import com.nabi.dto.recognition.RecognitionConfirmResponseDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmittedQuestion;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmittedQuestionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecognitionConfirmServiceImpl
        implements RecognitionConfirmService {

    private final ProblemSubmissionRepository
            problemSubmissionRepository;

    private final RecognitionJobRepository
            recognitionJobRepository;

    private final SubmittedQuestionRepository
            submittedQuestionRepository;


    // ========================================
    // 1. 인식 결과 최종 확인
    // ========================================

    @Override
    @Transactional
    public RecognitionConfirmResponseDto confirmRecognition(

        Long memberId,

        Long submissionId,

        RecognitionConfirmRequestDto request

    ) {

        // 1-1. 요청 데이터 검증
        if (request == null) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "최종 확인 정보가 존재하지 않습니다."
            );
        }


        // 1-2. 제출 정보 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(
                    memberId,
                    submissionId
                );


        // 1-3. 제출 내 전체 문항 조회
        List<SubmittedQuestion> allQuestions =
                submittedQuestionRepository
                    .findBySubmission_SubmissionIdOrderBySortNoAsc(
                        submissionId
                    );


        // 1-4. GROUP을 제외한 실제 문항 조회
        List<SubmittedQuestion> actualQuestions =
                allQuestions.stream()

                    .filter(question ->
                        !"GROUP".equals(
                            question.getQuestionType()
                        )
                    )

                    .collect(Collectors.toList());


        // 1-5. 실제 문항 존재 여부 확인
        if (actualQuestions.isEmpty()) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "최종 확인할 문항이 존재하지 않습니다."
            );
        }


        // 1-6. 요청 문항 ID 검증
        validateConfirmedQuestions(

            request.getConfirmedQuestionIds(),

            actualQuestions

        );


        // 1-7. 중복 최종 확인 요청 처리
        if (
            "CONFIRMED".equals(submission.getStatus())

            && submission.getConfirmedAt() != null
        ) {

            return buildConfirmResponse(

                submission,

                actualQuestions

            );
        }


        // 1-8. 제출 및 인식 상태 검증
        validateSubmission(submission);


        // 1-9. 재검사 진행 여부 확인
        validateRetryStatus(submissionId);


        // 1-10. 인식 확인 필요 문항 검증
        validateReviewQuestions(
            actualQuestions,
            request.getAcknowledgedQuestionIds()
        );
        
        // 공통 지문의 인식 오류 검증
        for (SubmittedQuestion question : allQuestions) {

            if ("GROUP".equals(question.getQuestionType())) {

                if (
                    question.getQuestionText() == null

                    || question.getQuestionText().isBlank()

                    || Boolean.TRUE.equals(
                        question.getNeedsReview()
                    )
                ) {

                    throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "공통 지문의 인식 내용을 확인해 주세요."
                    );
                }
            }
        }


        // 1-11. 최종 확인 시간 생성
        LocalDateTime confirmedAt =
                LocalDateTime.now()
                    .truncatedTo(ChronoUnit.MICROS);


        // ========================================
        // 2. 전체 문항 확인 정보 저장
        // ========================================

        for (SubmittedQuestion question : allQuestions) {

            question.setReviewedAt(
                confirmedAt
            );
        }


        // ========================================
        // 3. 제출 정보 최종 확인
        // ========================================

        submission.setStatus("CONFIRMED");

        submission.setConfirmedAt(
            confirmedAt
        );


        // ========================================
        // 4. 최종 확인 결과 반환
        // ========================================

        return buildConfirmResponse(

            submission,

            actualQuestions

        );
    }


    // ========================================
    // 5. 제출 정보 및 소유권 검증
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
    // 6. 제출 및 인식 상태 검증
    // ========================================

    private void validateSubmission(
        ProblemSubmission submission
    ) {

        // 6-1. 제출 상태 확인
        if (

            !"DRAFT".equals(submission.getStatus())

            || submission.getConfirmedAt() != null

        ) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "현재 제출 상태에서는 최종 확인할 수 없습니다."
            );
        }


        // 6-2. 직접 입력 문항은 OCR 작업 없음
        if ("TEXT".equals(submission.getInputType())) {

            return;
        }


        // 6-3. 최초 인식 작업 조회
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


        // 6-4. 인식 완료 여부 확인
        if (!"SUCCESS".equals(job.getStatus())) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "문제 인식이 완료되지 않았습니다."
            );
        }
    }


    // ========================================
    // 7. 재검사 진행 여부 검증
    // ========================================

    private void validateRetryStatus(
        Long submissionId
    ) {

        boolean retryInProgress =
                submittedQuestionRepository
                    .existsBySubmission_SubmissionIdAndRecognitionRetryInProgressTrue(
                        submissionId
                    );


        if (retryInProgress) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "AI 재검사가 진행 중인 문항이 있습니다."
            );
        }
    }


    // ========================================
    // 8. 최종 확인 요청 문항 검증
    // ========================================

    private void validateConfirmedQuestions(

        List<Long> confirmedQuestionIds,

        List<SubmittedQuestion> actualQuestions

    ) {

        // 8-1. 요청 문항 목록 검증
        if (

            confirmedQuestionIds == null

            || confirmedQuestionIds.isEmpty()

            || confirmedQuestionIds.contains(null)

        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "최종 확인할 문항 정보가 올바르지 않습니다."
            );
        }


        // 8-2. 요청 문항 ID Set 변환
        Set<Long> requestedIds =
                new HashSet<>(
                    confirmedQuestionIds
                );


        // 8-3. 중복 문항 ID 검증
        if (
            requestedIds.size()
                != confirmedQuestionIds.size()
        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "중복된 문항 ID가 존재합니다."
            );
        }


        // 8-4. 실제 제출 문항 ID 조회
        Set<Long> actualIds =
                actualQuestions.stream()

                    .map(SubmittedQuestion::getQuestionId)

                    .collect(Collectors.toSet());


        // 8-5. 요청 문항과 실제 문항 비교
        if (!actualIds.equals(requestedIds)) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "최종 확인 문항이 실제 제출 문항과 일치하지 않습니다."
            );
        }
    }


	 // ========================================
	 // 9. 확인 필요 문항 검증
	 // ========================================
	
	 private void validateReviewQuestions(
	
	     List<SubmittedQuestion> actualQuestions,
	
	     List<Long> acknowledgedQuestionIds
	
	 ) {
	
	     // 9-1. 사용자 확인 문항 ID 목록 생성
	     Set<Long> acknowledgedIds = new HashSet<>();
	
	
	     if (acknowledgedQuestionIds != null) {
	
	         if (acknowledgedQuestionIds.contains(null)) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.BAD_REQUEST,
	                 "확인 문항 정보가 올바르지 않습니다."
	             );
	         }
	
	         acknowledgedIds.addAll(
	             acknowledgedQuestionIds
	         );
	
	         if (
	             acknowledgedIds.size()
	                 != acknowledgedQuestionIds.size()
	         ) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.BAD_REQUEST,
	                 "중복된 확인 문항이 존재합니다."
	             );
	         }
	     }
	
	
	     // 9-2. 실제 문항 ID 목록
	     Set<Long> actualIds =
	             actualQuestions.stream()
	
	                 .map(SubmittedQuestion::getQuestionId)
	
	                 .collect(Collectors.toSet());
	
	
	     // 다른 제출 문항 ID 포함 방지
	     if (!actualIds.containsAll(acknowledgedIds)) {
	
	         throw new ResponseStatusException(
	             HttpStatus.BAD_REQUEST,
	             "현재 제출에 포함되지 않은 문항입니다."
	         );
	     }
	
	
	     // 9-3. 개별 문항 검증
	     for (SubmittedQuestion question : actualQuestions) {
	
	         String questionNo =
	                 question.getQuestionNo();
	
	
	         // 문제 내용 확인
	         if (
	             question.getQuestionText() == null
	
	             || question.getQuestionText().isBlank()
	         ) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 questionNo
	                 + "번 문항의 문제 내용을 확인해 주세요."
	             );
	         }
	
	
	         // 재검사 진행 중인 문항 확인
	         if (Boolean.TRUE.equals(
	             question.getRecognitionRetryInProgress()
	         )) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 questionNo
	                 + "번 문항의 AI 재검사가 진행 중입니다."
	             );
	         }
	
	
	         // 학생 답안 존재 여부
	         boolean hasAnswer =
	
	                 question.getStudentAnswer() != null
	
	                 && !question.getStudentAnswer().isBlank();
	
	
	         // AI 인식 확인 필요 여부
	         boolean needsReview =
	                 Boolean.TRUE.equals(
	                     question.getNeedsReview()
	                 );
	
	
	         // 사용자가 직접 확인했는지 검증
	         boolean acknowledged =
	                 acknowledgedIds.contains(
	                     question.getQuestionId()
	                 );
	
	
	         // 불확실 문항 및 미작성 답안은 명시적 확인 필요
	         if (
	             (needsReview || !hasAnswer)
	
	             && !acknowledged
	         ) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 questionNo
	                 + "번 문항의 인식 결과를 확인해 주세요."
	             );
	         }
	
	
	         // 답안 인식 불가 상태 검증
	         if (
	             "UNREADABLE".equals(
	                 question.getAnswerStatus()
	             )
	             && !hasAnswer
	         ) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 questionNo
	                 + "번 문항의 학생 답안을 확인해 주세요."
	             );
	         }
	
	
	         // 불명확한 답안 또는 허용되지 않은 표시 검증
	         if (
	             (
	                 "AMBIGUOUS".equals(
	                     question.getAnswerStatus()
	                 )
	
	                 || "UNSUPPORTED_MARK".equals(
	                     question.getAnswerStatus()
	                 )
	             )
	
	             && !hasAnswer
	         ) {
	
	             throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 questionNo
	                 + "번 문항의 답안을 직접 확인해 주세요."
	             );
	         }
	     }
	 }


    // ========================================
    // 10. 최종 확인 응답 생성
    // ========================================

    private RecognitionConfirmResponseDto buildConfirmResponse(

        ProblemSubmission submission,

        List<SubmittedQuestion> actualQuestions

    ) {

        // 10-1. 전체 실제 문항 수
        int questionCount =
                actualQuestions.size();


        // 10-2. 최종 확인 문항 수
        int confirmedQuestionCount =
                (int) actualQuestions.stream()

                    .filter(question ->
                        question.getReviewedAt() != null
                    )

                    .count();


        // 10-3. 미작성 답안 수
        int blankAnswerCount =
                (int) actualQuestions.stream()

                    .filter(question ->

                        question.getStudentAnswer() == null

                        || question.getStudentAnswer().isBlank()

                    )

                    .count();


        // 10-4. 채점 가능 여부
        boolean canGrade =

                "CONFIRMED".equals(
                    submission.getStatus()
                )

                && submission.getConfirmedAt() != null

                && questionCount > 0

                && questionCount == confirmedQuestionCount;


        // 10-5. 최종 확인 결과 반환
        return RecognitionConfirmResponseDto.builder()

                .submissionId(
                    submission.getSubmissionId()
                )

                .success(true)

                .status(
                    submission.getStatus()
                )

                .questionCount(
                    questionCount
                )

                .confirmedQuestionCount(
                    confirmedQuestionCount
                )

                .blankAnswerCount(
                    blankAnswerCount
                )

                .canGrade(canGrade)

                .confirmedAt(
                    submission.getConfirmedAt()
                )

                .message(
                    "인식 결과 확인이 완료되었습니다."
                )

                .build();
    }

}
