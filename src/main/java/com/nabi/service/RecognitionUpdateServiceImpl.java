package com.nabi.service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.AiChoiceDto;
import com.nabi.dto.recognition.QuestionUpdateRequestDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmittedQuestion;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmittedQuestionRepository;

import com.nabi.util.RecognitionRetryPolicy;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecognitionUpdateServiceImpl
        implements RecognitionUpdateService {

    private final ProblemSubmissionRepository
            problemSubmissionRepository;

    private final RecognitionJobRepository
            recognitionJobRepository;

    private final SubmittedQuestionRepository
            submittedQuestionRepository;

    private final ObjectMapper objectMapper;


    // ========================================
    // 1. 인식 문항 수정
    // ========================================

    @Override
    @Transactional
    public SubmittedQuestionDto updateQuestion(

        Long memberId,
        Long submissionId,
        Long questionId,
        QuestionUpdateRequestDto request

    ) {

        // 1-1. 요청 데이터 검증
        if (request == null) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "수정할 문항 정보가 없습니다."
            );
        }


        // 1-2. 제출 정보 및 소유권 확인
        ProblemSubmission submission =
                findOwnedSubmission(
                    memberId,
                    submissionId
                );


        // 1-3. 수정 가능한 상태인지 확인
        validateSubmissionStatus(submission);


        // 1-4. 인식 작업 완료 여부 확인
        validateRecognitionStatus(submission);


        // 1-5. 수정 대상 문항 조회
        SubmittedQuestion question =
                submittedQuestionRepository
                    .findBySubmission_SubmissionIdAndQuestionId(
                        submissionId,
                        questionId
                    )
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "수정할 문항이 존재하지 않습니다."
                        )
                    );
        
        // 재검사 진행 중에는 문항 수정 불가
        if (Boolean.TRUE.equals(
            question.getRecognitionRetryInProgress()
        )) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "AI 재검사가 진행 중인 문항입니다."
            );
        }

        // 1-6. 확인 완료된 문항 수정 방지
        if (question.getReviewedAt() != null) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "이미 확인이 완료된 문항입니다."
            );
        }


        // 1-7. 문제 내용 검증
        validateQuestionText(
            request.getQuestionText()
        );


        // ========================================
        // 2. 문제 및 지문 수정
        // ========================================

        question.setQuestionText(
            request.getQuestionText().trim()
        );

        question.setPassage(
            normalizeText(request.getPassage())
        );


        // ========================================
        // 3. 문항 유형별 수정
        // ========================================


		if ("GROUP".equals(question.getQuestionType())) {
		
		    // 공통 지문은 객관식 보기 및 답안 대상 제외
		    question.setChoices(null);
		
		    question.setStudentAnswer(null);
		
		    question.setAnswerStatus(null);
		
		    question.setAnswerFailureType(null);
		
		
		    // 공통 지문은 학생 풀이 과정 대상 제외
		    question.setStudentSolution(null);
		
		    question.setSolutionStatus(null);
		
		    question.setSolutionFailureType(null);
		
		
		    // 공통 지문 직접 수정 완료 처리
		    question.setNeedsReview(false);
		
		    question.setReviewReason(null);
		
		} else {


            // 3-1. 객관식 보기 검증
            validateChoices(
                question.getQuestionType(),
                request.getChoices()
            );


            // 3-2. 객관식 보기 저장
            question.setChoices(
                toJson(request.getChoices())
            );


            // 3-3. 학생 답안 검증
            validateStudentAnswer(
                question.getQuestionType(),
                request.getStudentAnswer(),
                request.getChoices()
            );



	         // 3-4. 학생 답안 저장
	         String studentAnswer =
	                 normalizeText(
	                     request.getStudentAnswer()
	                 );
	
	         question.setStudentAnswer(studentAnswer);
	
	
	         // 사용자 직접 수정에 따른 답안 상태 갱신
	         if (studentAnswer == null) {
	
	             // 학생이 미작성 답안으로 확인한 경우
	             question.setAnswerStatus("BLANK");
	
	         } else {
	
	             // 사용자가 답안을 직접 입력한 경우
	             question.setAnswerStatus("RECOGNIZED");
	         }
	
	
	         // 기존 답안 인식 실패 원인 초기화
	         question.setAnswerFailureType(null);


            // 3-5. 수학 풀이 과정 저장
            boolean isMath =
                    submission.getSubjectCode() != null
                    && "MATH".equals(
                        submission.getSubjectCode()
                                  .getSubjectCode()
                    );


			if (isMath) {
			
			    // 학생 풀이 과정 정리
			    String studentSolution =
			            normalizeText(
			                request.getStudentSolution()
			            );
			
			
			    // 학생 풀이 과정 저장
			    question.setStudentSolution(
			        studentSolution
			    );
			
			
			    // 직접 수정에 따른 풀이 인식 상태 갱신
			    if (studentSolution == null) {
			
			        question.setSolutionStatus("BLANK");
			
			    } else {
			
			        question.setSolutionStatus("RECOGNIZED");
			    }
			
			
			    // 기존 풀이 인식 실패 원인 초기화
			    question.setSolutionFailureType(null);
			
			} else {
			
			    // 국어 및 영어는 풀이 과정 제외
			    question.setStudentSolution(null);
			
			    question.setSolutionStatus(null);
			
			    question.setSolutionFailureType(null);
			}

        }


        // ========================================
        // 4. 수정 결과 저장
        // ========================================
        // 사용자 직접 수정 여부 기록
        question.setRecognitionManualEdited(true);

        SubmittedQuestion updatedQuestion =
                submittedQuestionRepository.save(
                    question
                );



	     // ========================================
	     // 5. 수정된 문항 반환
	     // ========================================
	
	     SubmittedQuestionDto response =
	             updatedQuestion.toDto();
	
	
	     // AI 재검사 가능 여부 계산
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
    // 6. 제출 정보 및 소유권 확인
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
    // 7. 제출 상태 검증
    // ========================================

    private void validateSubmissionStatus(
		ProblemSubmission submission
	) {

	    if (
	        !"DRAFT".equals(submission.getStatus())
	        || submission.getConfirmedAt() != null
	    ) {

	        throw new ResponseStatusException(
	            HttpStatus.CONFLICT,
	            "현재 상태에서는 문항을 수정할 수 없습니다."
	        );
	    }
	}


	 // ========================================
	 // 8. 인식 상태 검증
	 // ========================================
	
	 private void validateRecognitionStatus(
	     ProblemSubmission submission
	 ) {
	
	     // IMAGE / PDF / TEXT 공통 인식 작업 조회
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
	
	
	 // 인식 완료 여부 확인
	 if (!"SUCCESS".equals(job.getStatus())) {
	
		 throw new ResponseStatusException(
		     HttpStatus.CONFLICT,
		     "문제 인식이 완료되지 않았습니다."
		         );
		     }
	 }



    // ========================================
    // 9. 문제 내용 검증
    // ========================================

    private void validateQuestionText(
        String questionText
    ) {

        if (
            questionText == null
            || questionText.isBlank()
        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "문제 내용은 비워둘 수 없습니다."
            );
        }
    }


    // ========================================
    // 10. 객관식 보기 검증
    // ========================================

    private void validateChoices(

        String questionType,
        List<AiChoiceDto> choices

    ) {

        // 객관식은 최소 2개의 보기 필요
        if ("MULTIPLE_CHOICE".equals(questionType)) {

            if (
                choices == null
                || choices.size() < 2
            ) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "객관식 보기는 2개 이상이어야 합니다."
                );
            }
        }

        if (choices == null) {

            return;
        }

        Set<Integer> choiceNumbers =
                new HashSet<>();

        for (AiChoiceDto choice : choices) {

            // 보기 번호 검증
            if (
                choice == null
                || choice.getNo() == null
                || choice.getNo() < 1
            ) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "보기 번호가 올바르지 않습니다."
                );
            }

            // 보기 번호 중복 방지
            if (!choiceNumbers.add(choice.getNo())) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "중복된 보기 번호가 존재합니다."
                );
            }

            // 보기 내용 검증
            if (
                choice.getText() == null
                || choice.getText().isBlank()
            ) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "보기 내용을 비워둘 수 없습니다."
                );
            }
        }
    }


    // ========================================
    // 11. 학생 답안 검증
    // ========================================

    private void validateStudentAnswer(

        String questionType,
        String studentAnswer,
        List<AiChoiceDto> choices

    ) {

        // 답안 미작성 허용
        if (
            studentAnswer == null
            || studentAnswer.isBlank()
        ) {

            return;
        }

        // 객관식 답안 검증
        if ("MULTIPLE_CHOICE".equals(questionType)) {

            String answer = studentAnswer.trim();

            boolean validAnswer =
                    choices != null
                    && choices.stream()
                        .anyMatch(choice ->
                            String.valueOf(choice.getNo())
                                  .equals(answer)
                        );

            if (!validAnswer) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "존재하지 않는 보기 번호입니다."
                );
            }
        }
    }


    // ========================================
    // 12. 빈 문자열 처리
    // ========================================

    private String normalizeText(String value) {

        if (
            value == null
            || value.isBlank()
        ) {

            return null;
        }

        return value.trim();
    }


    // ========================================
    // 13. 객체를 JSON 문자열로 변환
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
                "문항 데이터를 JSON으로 변환하지 못했습니다.",
                e
            );
        }
    }

}