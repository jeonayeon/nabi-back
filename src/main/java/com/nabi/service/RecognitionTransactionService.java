package com.nabi.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.recognition.AiRecognizedQuestionDto;
import com.nabi.dto.recognition.RecognitionFileResultDto;
import com.nabi.dto.RecognitionJobDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmissionFile;
import com.nabi.entity.SubmittedQuestion;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmissionFileRepository;
import com.nabi.repository.SubmittedQuestionRepository;

import com.nabi.service.credit.RecognitionCreditService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecognitionTransactionService {

    private final RecognitionJobRepository recognitionJobRepository;

    private final ProblemSubmissionRepository problemSubmissionRepository;

    private final SubmissionFileRepository submissionFileRepository;

    private final SubmittedQuestionRepository submittedQuestionRepository;

    private final ObjectMapper objectMapper;
    
    // 인식 크레딧 관리 서비스
    private final RecognitionCreditService recognitionCreditService;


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
        

	     // 2-3-1. 문제 입력 유형 확인
	     String inputType = submission.getInputType();
	
	     boolean isText = "TEXT".equals(inputType);
	
	
	     // 2-3-2. 지원 입력 유형 검증
	     if (!isText
	             && !"IMAGE".equals(inputType)
	             && !"PDF".equals(inputType)) {
	
	         throw new IllegalStateException(
	             "지원하지 않는 문제 입력 유형입니다."
	         );
	     }
	
	
	     // 2-3-3. 인식 결과 존재 여부 검증
	     if (fileResults == null || fileResults.isEmpty()) {
	
	         throw new IllegalStateException(
	             "저장할 인식 결과가 없습니다."
	         );
	     }
	
	
	     // 2-3-4. 직접 입력 전용 검증
	     if (isText) {
	
	         // 직접 입력 원본 존재 여부 확인
	         if (submission.getOriginalText() == null
	                 || submission.getOriginalText().isBlank()) {
	
	             throw new IllegalStateException(
	                 "직접 입력한 문제 원본이 존재하지 않습니다."
	             );
	         }
	
	         // 직접 입력은 하나의 인식 결과로 처리
	         if (fileResults.size() != 1) {
	
	             throw new IllegalStateException(
	                 "직접 입력 인식 결과는 하나의 결과 단위로 반환되어야 합니다."
	             );
	         }
	     }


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
		
		    // 인식 결과 데이터 검증
		    if (fileResult == null
		            || fileResult.getRecognitionResult() == null) {
		
		        throw new IllegalStateException(
		            "AI 인식 결과가 존재하지 않습니다."
		        );
		    }
		
		
		    // 원본 파일 초기화
		    SubmissionFile file = null;
		
		
		    // ========================================
		    // TEXT 직접 입력 처리
		    // ========================================
		
		    if (isText) {
		
		        // 직접 입력에는 원본 파일이 존재하지 않음
		        if (fileResult.getFileId() != null) {
		
		            throw new IllegalStateException(
		                "직접 입력 인식 결과에는 파일 ID가 존재할 수 없습니다."
		            );
		        }
		
		    } else {
		
		        // ========================================
		        // IMAGE / PDF 원본 파일 처리
		        // ========================================
		
		        // 파일 ID 존재 여부 검증
		        if (fileResult.getFileId() == null) {
		
		            throw new IllegalStateException(
		                "인식 결과의 원본 파일 ID가 누락되었습니다."
		            );
		        }
		
		
		        // 현재 제출 정보에 속한 원본 파일 조회
		        file = submissionFileRepository
		
		            .findBySubmission_SubmissionIdAndFileId(
		
		                submission.getSubmissionId(),
		
		                fileResult.getFileId()
		
		            )
		
		            .orElseThrow(() ->
		
		                new IllegalArgumentException(
		                    "원본 파일이 존재하지 않습니다."
		                )
		
		            );
		    }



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
            	// 직접 입력 문항의 이미지 위치 정보 검증
            	if (isText && aiQuestion.getImageRegion() != null) {

            	    throw new IllegalStateException(
            	        "직접 입력 문항에는 이미지 위치 정보가 존재할 수 없습니다."
            	    );
            	}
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
		// 4. 인식 기본 크레딧 사용 확정
		// ========================================

		recognitionCreditService.completeBase(
		        submission.getMember().getMemberId(),
		        jobId
		);

		// ========================================
		// 5. 인식 결과 저장 완료 및 추가 결제 대기
		// ========================================

		job.setStatus("PAYMENT_PENDING");

		job.setErrorMessage(null);

		job.setFinishedAt(LocalDateTime.now());

		recognitionJobRepository.save(job);
    }
    
	 // ========================================
	 // 인식 문항별 크레딧 추가 결제
	 // ========================================
	
	 @Transactional
	 public void settleRecognition(
	         Long memberId,
	         Long jobId) {
	
	     // 1. 인식 작업 잠금 조회
	     RecognitionJob job =
	             recognitionJobRepository
	                 .findByIdForUpdate(jobId)
	                 .orElseThrow(() ->
	                     new ResponseStatusException(
	                         HttpStatus.NOT_FOUND,
	                         "인식 작업이 존재하지 않습니다."
	                     )
	                 );
	
	
	     // 2. 제출 정보 조회
	     ProblemSubmission submission =
	             problemSubmissionRepository
	                 .findById(job.getSubmissionId())
	                 .orElseThrow(() ->
	                     new ResponseStatusException(
	                         HttpStatus.NOT_FOUND,
	                         "문제 제출 정보가 존재하지 않습니다."
	                     )
	                 );
	
	
	     // 3. 회원 소유권 검증
	     if (memberId == null
	             || submission.getMember() == null
	             || !memberId.equals(
	                 submission.getMember().getMemberId()
	             )) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.FORBIDDEN,
	                 "본인의 인식 작업만 결제할 수 있습니다."
	         );
	     }
	
	
	     // 4. 이미 결제 완료된 요청 중복 처리 방지
	     if ("SUCCESS".equals(job.getStatus())) {
	
	         return;
	     }
	
	
	     // 5. 추가 결제 가능 상태 확인
	     if (!"PAYMENT_PENDING".equals(job.getStatus())) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "추가 결제가 가능한 상태가 아닙니다."
	         );
	     }
	
	
	     // 6. 실제 인식 문항 목록 조회
	     List<SubmittedQuestion> questions =
	             submittedQuestionRepository
	                 .findBySubmission_SubmissionIdOrderBySortNoAsc(
	                     submission.getSubmissionId()
	                 );
	
	
	     // 7. GROUP 제외 실제 문항 수 계산
	     int questionCount = Math.toIntExact(
	             questions.stream()
	                 .filter(question ->
	                     !"GROUP".equals(question.getQuestionType())
	                 )
	                 .count()
	     );
	
	
	     // 8. 문항 수 검증
	     if (questionCount <= 0) {
	
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "결제할 인식 문항이 없습니다."
	         );
	     }
	
	
	     // 9. 실제 문항 수에 따른 크레딧 추가 차감
	     recognitionCreditService.chargeQuestions(
	             memberId,
	             jobId,
	             questionCount
	     );
	
	
	     // 10. 인식 및 결제 최종 완료 처리
	     job.setStatus("SUCCESS");
	
	     job.setErrorMessage(null);
	
	     job.setFinishedAt(LocalDateTime.now());
	
	     recognitionJobRepository.save(job);
	 }
	 
	// ========================================
	// 회원의 미완료 인식 작업 조회
	// ========================================

	@Transactional(readOnly = true)
	public RecognitionJobDto getOutstandingJob(
	        Long memberId) {

	    List<RecognitionJob> jobs =
	            recognitionJobRepository
	                .findOutstandingJobs(memberId);

	    if (jobs.isEmpty()) {

	        return null;
	    }

	    return jobs.get(0).toDto();
	}


	// ========================================
	// 인식 작업 실패 및 기본 크레딧 환불
	// ========================================

	@Transactional
	public void failRecognition(
	        Long jobId,
	        String errorMessage) {

	    // 1. 인식 작업 잠금 조회
	    RecognitionJob job =
	            recognitionJobRepository
	                .findByIdForUpdate(jobId)
	                .orElseThrow(() ->
	                    new IllegalArgumentException(
	                        "인식 작업이 존재하지 않습니다."
	                    )
	                );


	    // 2. 인식 진행 중인 작업만 실패 처리
	    if (!"PROCESSING".equals(job.getStatus())) {

	        return;
	    }


	    // 3. 제출 정보 조회
	    ProblemSubmission submission =
	            problemSubmissionRepository
	                .findById(job.getSubmissionId())
	                .orElseThrow(() ->
	                    new IllegalArgumentException(
	                        "문제 제출 정보가 존재하지 않습니다."
	                    )
	                );


	    // 4. 인식 기본 크레딧 환불
	    recognitionCreditService.refundBase(
	            submission.getMember().getMemberId(),
	            jobId
	    );


	    // 5. 인식 작업 실패 처리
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