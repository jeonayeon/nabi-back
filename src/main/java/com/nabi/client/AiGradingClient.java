
package com.nabi.client;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.grading.AiGradingQuestionDto;
import com.nabi.dto.grading.AiGradingRequestDto;
import com.nabi.dto.grading.AiGradingResponseDto;
import com.nabi.dto.grading.AiGradingResultDto;
import com.nabi.dto.grading.AiGradingUsageDto;
import com.nabi.dto.grading.AiRetryGradingRequestDto;
import com.nabi.dto.grading.AiRetryGradingResponseDto;
import com.nabi.dto.grading.AiRetryGradingResultDto;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class AiGradingClient {

    private final RestTemplate restTemplate;

    private final String gradingUrl;
    
    // 재풀이 AI 채점 API URL
    private final String retryGradingUrl;


	// ========================================
	// 1. AI 채점 Client 초기화
	// ========================================
	public AiGradingClient(
	
	        @Value("${ai.grading.url}")
	        String gradingUrl,
	
	        @Value("${ai.server.url}")
	        String aiServerUrl,
	
	        @Value("${ai.grading.connect-timeout:5000}")
	        int connectTimeout,
	
	        @Value("${ai.grading.read-timeout:800000}")
	        int readTimeout
	
	) {
	
	    // 1-1. 최초 AI 채점 API URL
	    this.gradingUrl = gradingUrl;
	
	    // 1-2. 재풀이 AI 채점 API URL
	    this.retryGradingUrl =
	            aiServerUrl.replaceAll("/+$", "")
	            + "/api/grading/retry";
	
	    // 1-3. HTTP 통신 설정
	    SimpleClientHttpRequestFactory factory =
	            new SimpleClientHttpRequestFactory();
	
	    factory.setConnectTimeout(connectTimeout);
	
	    factory.setReadTimeout(readTimeout);
	
	    // 1-4. RestTemplate 생성
	    this.restTemplate = new RestTemplate(factory);
	}


    // ========================================
    // 2. Python AI 채점 API 호출
    // ========================================

    public AiGradingResponseDto grade(
        AiGradingRequestDto request
    ) {

        // 2-1. 요청 데이터 검증
        validateRequest(request);


        // 2-2. HTTP Header 설정
        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(
            MediaType.APPLICATION_JSON
        );

        headers.setAccept(
            List.of(MediaType.APPLICATION_JSON)
        );


        // 2-3. HTTP 요청 객체 생성
        HttpEntity<AiGradingRequestDto> httpEntity =
                new HttpEntity<>(
                    request,
                    headers
                );


        try {

            log.info(
                "AI 채점 요청: submissionId={}, "
                + "attemptId={}, questionCount={}",

                request.getSubmissionId(),
                request.getAttemptId(),
                request.getQuestions().size()
            );


            // 2-4. Python 채점 API 호출
            ResponseEntity<AiGradingResponseDto> response =
                    restTemplate.postForEntity(

                        gradingUrl,

                        httpEntity,

                        AiGradingResponseDto.class

                    );


            // 2-5. HTTP 응답 상태 확인
            if (!response.getStatusCode().is2xxSuccessful()) {

                throw invalidResponse(
                    "AI 채점 서버 응답이 올바르지 않습니다."
                );
            }


            // 2-6. 응답 데이터 조회
            AiGradingResponseDto result =
                    response.getBody();


            // 2-7. AI 응답 데이터 검증
            validateResponse(
                request,
                result
            );


            // 2-8. 채점 결과 로그
            log.info(

                "AI 채점 응답: submissionId={}, "
                + "attemptId={}, success={}, "
                + "correctCount={}, incorrectCount={}, "
                + "ungradableCount={}, failedCount={}",

                result.getSubmissionId(),
                result.getAttemptId(),
                result.getSuccess(),
                result.getCorrectCount(),
                result.getIncorrectCount(),
                result.getUngradableCount(),
                result.getFailedCount()

            );


            // 2-9. AI 토큰 사용량 기록
            logUsage(result.getUsage());


            return result;


        } catch (ResourceAccessException e) {

            log.error(
                "AI 채점 서버 연결 또는 응답 오류: {}",
                e.getClass().getSimpleName()
            );

            throw new ResponseStatusException(

                HttpStatus.GATEWAY_TIMEOUT,

                "AI 채점 서버 연결 또는 "
                + "응답 대기 시간이 초과되었습니다.",

                e
            );


        } catch (RestClientException e) {

            log.error(
                "AI 채점 API 호출 실패: {}",
                e.getClass().getSimpleName()
            );

            throw new ResponseStatusException(

                HttpStatus.BAD_GATEWAY,

                "AI 채점 서버와 통신하지 못했습니다.",

                e
            );
        }
    }


    // ========================================
    // 3. 채점 요청 데이터 검증
    // ========================================

    private void validateRequest(
        AiGradingRequestDto request
    ) {

        if (request == null) {

            throw new IllegalArgumentException(
                "채점 요청 정보가 존재하지 않습니다."
            );
        }


        if (
            request.getSubmissionId() == null
            || request.getSubmissionId() <= 0
        ) {

            throw new IllegalArgumentException(
                "제출 ID가 올바르지 않습니다."
            );
        }


        if (
            request.getAttemptId() == null
            || request.getAttemptId() <= 0
        ) {

            throw new IllegalArgumentException(
                "채점 시도 ID가 올바르지 않습니다."
            );
        }


        if (
            request.getSubjectCode() == null
            || request.getSubjectCode().isBlank()
        ) {

            throw new IllegalArgumentException(
                "과목 코드가 존재하지 않습니다."
            );
        }


        if (
            request.getQuestions() == null
            || request.getQuestions().isEmpty()
        ) {

            throw new IllegalArgumentException(
                "채점할 문항이 존재하지 않습니다."
            );
        }


        Set<Long> questionIds = new HashSet<>();


        for (AiGradingQuestionDto question :
                request.getQuestions()) {

            if (
                question == null
                || question.getQuestionId() == null
                || question.getQuestionId() <= 0
            ) {

                throw new IllegalArgumentException(
                    "채점 문항 ID가 올바르지 않습니다."
                );
            }


            // 중복 문항 차단
            if (!questionIds.add(question.getQuestionId())) {

                throw new IllegalArgumentException(
                    "중복된 채점 문항이 존재합니다."
                );
            }


            // 최종 확인 여부
            if (!Boolean.TRUE.equals(question.getReviewed())) {

                throw new IllegalArgumentException(
                    question.getQuestionNo()
                    + "번 문항의 최종 확인이 "
                    + "완료되지 않았습니다."
                );
            }


            // GROUP 문항 채점 차단
            if ("GROUP".equals(question.getQuestionType())) {

                throw new IllegalArgumentException(
                    "공통 지문은 직접 채점할 수 없습니다."
                );
            }


            // 문제 내용 검증
            if (
                question.getQuestionText() == null
                || question.getQuestionText().isBlank()
            ) {

                throw new IllegalArgumentException(
                    question.getQuestionNo()
                    + "번 문항의 문제 내용이 없습니다."
                );
            }


            // 보기 목록이 null이면 빈 배열로 전달
            if (question.getChoices() == null) {

                question.setChoices(List.of());
            }
        }
    }


    // ========================================
    // 4. AI 채점 응답 검증
    // ========================================

    private void validateResponse(

        AiGradingRequestDto request,

        AiGradingResponseDto response

    ) {

        // 4-1. 응답 데이터 존재 여부
        if (response == null) {

            throw invalidResponse(
                "AI 채점 응답이 비어 있습니다."
            );
        }


        // 4-2. 제출 ID 검증
        if (!Objects.equals(

            request.getSubmissionId(),

            response.getSubmissionId()

        )) {

            throw invalidResponse(
                "AI 채점 응답의 제출 ID가 일치하지 않습니다."
            );
        }


        // 4-3. 채점 시도 ID 검증
        if (!Objects.equals(

            request.getAttemptId(),

            response.getAttemptId()

        )) {

            throw invalidResponse(
                "AI 채점 시도 ID가 일치하지 않습니다."
            );
        }


        // 4-4. 전체 문항 수 검증
        if (!Objects.equals(

            request.getQuestions().size(),

            response.getQuestionCount()

        )) {

            throw invalidResponse(
                "요청 문항 수와 채점 문항 수가 "
                + "일치하지 않습니다."
            );
        }


        List<AiGradingResultDto> results =
                response.getResults();


        if (
            results == null
            || results.isEmpty()
            || results.size() != request.getQuestions().size()
        ) {

            throw invalidResponse(
                "AI 문항별 채점 결과가 올바르지 않습니다."
            );
        }


        // 4-5. 요청 문항 ID 목록
        Set<Long> requestedIds =
                request.getQuestions().stream()

                    .map(
                        AiGradingQuestionDto::getQuestionId
                    )

                    .collect(Collectors.toSet());


        Set<Long> responseIds = new HashSet<>();


        int correctCount = 0;

        int incorrectCount = 0;

        int ungradableCount = 0;

        int failedCount = 0;


        // 4-6. 개별 문항 결과 검증
        for (AiGradingResultDto result : results) {

            if (
                result == null
                || result.getQuestionId() == null
            ) {

                throw invalidResponse(
                    "채점 결과 문항 ID가 누락되었습니다."
                );
            }


            if (!responseIds.add(result.getQuestionId())) {

                throw invalidResponse(
                    "중복된 AI 채점 결과가 존재합니다."
                );
            }


            validateSingleResult(result);


            if ("SUCCESS".equals(result.getStatus())) {

                if (Boolean.TRUE.equals(result.getIsCorrect())) {

                    correctCount++;

                } else {

                    incorrectCount++;
                }

            } else if (
                "UNGRADABLE".equals(result.getStatus())
            ) {

                ungradableCount++;

            } else if (
                "FAILED".equals(result.getStatus())
            ) {

                failedCount++;
            }
        }


        // 4-7. 요청 및 응답 문항 ID 비교
        if (!requestedIds.equals(responseIds)) {

            throw invalidResponse(
                "요청 문항과 응답 문항이 일치하지 않습니다."
            );
        }


        // 4-8. 전체 채점 집계 검증
        if (
            !Objects.equals(
                correctCount,
                response.getCorrectCount()
            )

            || !Objects.equals(
                incorrectCount,
                response.getIncorrectCount()
            )

            || !Objects.equals(
                ungradableCount,
                response.getUngradableCount()
            )

            || !Objects.equals(
                failedCount,
                response.getFailedCount()
            )
        ) {

            throw invalidResponse(
                "AI 채점 결과 집계가 일치하지 않습니다."
            );
        }


        // 4-9. 성공 여부 일관성 확인
        if (!Objects.equals(

            failedCount == 0,

            response.getSuccess()

        )) {

            throw invalidResponse(
                "AI 채점 성공 여부가 일치하지 않습니다."
            );
        }


        // 4-10. 토큰 사용량 검증
        AiGradingUsageDto usage = response.getUsage();

        if (
            usage == null
            || usage.getInputTokens() == null
            || usage.getOutputTokens() == null
            || usage.getInputTokens() < 0
            || usage.getOutputTokens() < 0
        ) {

            throw invalidResponse(
                "AI 토큰 사용량 정보가 올바르지 않습니다."
            );
        }
    }


    // ========================================
    // 5. 개별 채점 결과 검증
    // ========================================

    private void validateSingleResult(
        AiGradingResultDto result
    ) {

        String status = result.getStatus();


        // 5-1. 채점 상태 검증
        if (
            !"SUCCESS".equals(status)
            && !"UNGRADABLE".equals(status)
            && !"FAILED".equals(status)
        ) {

            throw invalidResponse(
                "올바르지 않은 문항별 채점 상태입니다."
            );
        }


        // 5-2. 정상 채점 결과 검증
        if ("SUCCESS".equals(status)) {

            if (
                result.getCorrectAnswer() == null
                || result.getCorrectAnswer().isBlank()

                || result.getIsCorrect() == null

                || result.getScore() == null

                || result.getExplanation() == null
                || result.getExplanation().isBlank()

                || result.getFailureReason() != null
            ) {

                throw invalidResponse(
                    "정상 채점 결과의 필수 데이터가 "
                    + "누락되었거나 올바르지 않습니다."
                );
            }


            // 점수와 정오답 일치 여부
            BigDecimal expectedScore =
                    Boolean.TRUE.equals(result.getIsCorrect())

                        ? BigDecimal.valueOf(100)

                        : BigDecimal.ZERO;


            if (
                result.getScore().compareTo(expectedScore) != 0
            ) {

                throw invalidResponse(
                    "정오답 여부와 문항 점수가 "
                    + "일치하지 않습니다."
                );
            }


            // 정답 문항의 오답 원인 검증
            if (
                Boolean.TRUE.equals(result.getIsCorrect())

                && (
                    result.getReasonType() != null
                    || result.getErrorAnalysis() != null
                )
            ) {

                throw invalidResponse(
                    "정답 문항에 오답 분석 정보가 존재합니다."
                );
            }


            // 오답 분석 정보 검증
            if (
                Boolean.FALSE.equals(result.getIsCorrect())

                && (
                    result.getReasonType() == null
                    || result.getReasonType().isBlank()

                    || result.getErrorAnalysis() == null
                    || result.getErrorAnalysis().isBlank()
                )
            ) {

                throw invalidResponse(
                    "오답 원인 분석 정보가 누락되었습니다."
                );
            }

        } else {

            // 5-3. 채점 불가 및 실패 결과 검증
            if (
                result.getIsCorrect() != null
                || result.getScore() != null
                || result.getCorrectAnswer() != null
                || result.getExplanation() != null
                || result.getFeedback() != null
                || result.getReasonType() != null
                || result.getErrorAnalysis() != null
            ) {

                throw invalidResponse(
                    "채점 불가 또는 실패 문항의 "
                    + "데이터가 올바르지 않습니다."
                );
            }


            if (
                result.getFailureReason() == null
                || result.getFailureReason().isBlank()
            ) {

                throw invalidResponse(
                    "채점 불가 또는 실패 사유가 없습니다."
                );
            }
        }


        // 5-4. DB 저장 가능한 단원명 길이 검증
        if (
            result.getUnitName() != null
            && result.getUnitName().length() > 200
        ) {

            throw invalidResponse(
                "채점 결과의 단원명 길이가 초과되었습니다."
            );
        }
    }


    // ========================================
    // 6. AI 토큰 사용량 로그
    // ========================================

    private void logUsage(
        AiGradingUsageDto usage
    ) {

        log.info(

            "AI 채점 토큰 사용량: inputTokens={}, "
            + "outputTokens={}",

            usage.getInputTokens(),

            usage.getOutputTokens()

        );
    }


    // ========================================
    // 7. 잘못된 AI 응답 예외 생성
    // ========================================

    private ResponseStatusException invalidResponse(
        String message
    ) {

        return new ResponseStatusException(

            HttpStatus.BAD_GATEWAY,

            message

        );
    }
    

	 // ========================================
	 // 8. Python AI 재풀이 채점 API 호출
	 // ========================================
	 public AiRetryGradingResponseDto gradeRetry(
	         AiRetryGradingRequestDto request
	 ) {
	
	     // 8-1. 재풀이 요청 데이터 검증
	     validateRetryRequest(request);
	
	     // 8-2. HTTP Header 설정
	     HttpHeaders headers = new HttpHeaders();
	
	     headers.setContentType(
	             MediaType.APPLICATION_JSON
	     );
	
	     headers.setAccept(
	             List.of(MediaType.APPLICATION_JSON)
	     );
	
	     // 8-3. HTTP 요청 객체 생성
	     HttpEntity<AiRetryGradingRequestDto> httpEntity =
	             new HttpEntity<>(
	                     request,
	                     headers
	             );
	
	     try {
	
	         // 8-4. AI 재풀이 채점 요청 로그
	         log.info(
	                 "AI 재풀이 채점 요청: "
	                 + "wrongNoteId={}, questionId={}, "
	                 + "subjectCode={}, questionType={}",
	
	                 request.getWrongNoteId(),
	                 request.getQuestionId(),
	                 request.getSubjectCode(),
	                 request.getQuestionType()
	         );
	
	         // 8-5. Python 재풀이 API 호출
	         ResponseEntity<AiRetryGradingResponseDto> response =
	                 restTemplate.postForEntity(
	
	                         retryGradingUrl,
	
	                         httpEntity,
	
	                         AiRetryGradingResponseDto.class
	                 );
	
	         // 8-6. HTTP 응답 상태 확인
	         if (!response.getStatusCode().is2xxSuccessful()) {
	
	             throw invalidResponse(
	                     "AI 재풀이 채점 서버 응답이 "
	                     + "올바르지 않습니다."
	             );
	         }
	
	         // 8-7. 응답 데이터 조회
	         AiRetryGradingResponseDto result =
	                 response.getBody();
	
	         // 8-8. AI 응답 데이터 검증
	         validateRetryResponse(
	                 request,
	                 result
	         );
	
	         // 8-9. 재풀이 채점 결과 로그
	         log.info(
	                 "AI 재풀이 채점 응답: "
	                 + "wrongNoteId={}, questionId={}, "
	                 + "success={}, status={}, isCorrect={}",
	
	                 result.getWrongNoteId(),
	                 result.getQuestionId(),
	                 result.getSuccess(),
	                 result.getResult().getStatus(),
	                 result.getResult().getIsCorrect()
	         );
	
	         // 8-10. 기존 토큰 사용량 로그 메서드 재사용
	         logUsage(result.getUsage());
	
	         return result;
	
	     } catch (ResourceAccessException e) {
	
	         log.error(
	                 "AI 재풀이 채점 서버 연결 또는 응답 오류: {}",
	                 e.getClass().getSimpleName()
	         );
	
	         throw new ResponseStatusException(
	                 HttpStatus.GATEWAY_TIMEOUT,
	                 "AI 재풀이 채점 서버 연결 또는 "
	                 + "응답 대기 시간이 초과되었습니다.",
	                 e
	         );
	
	     } catch (RestClientException e) {
	
	         log.error(
	                 "AI 재풀이 채점 API 호출 실패: {}",
	                 e.getClass().getSimpleName()
	         );
	
	         throw new ResponseStatusException(
	                 HttpStatus.BAD_GATEWAY,
	                 "AI 재풀이 채점 서버와 통신하지 못했습니다.",
	                 e
	         );
	     }
	 }


	// ========================================
	// 9. AI 재풀이 요청 데이터 검증
	// ========================================
	private void validateRetryRequest(
	        AiRetryGradingRequestDto request
	) {

	    // 9-1. 요청 데이터 존재 여부
	    if (request == null) {

	        throw new IllegalArgumentException(
	                "AI 재풀이 채점 요청 정보가 없습니다."
	        );
	    }

	    // 9-2. 오답노트 ID 검증
	    if (request.getWrongNoteId() == null
	            || request.getWrongNoteId() <= 0) {

	        throw new IllegalArgumentException(
	                "오답노트 ID가 올바르지 않습니다."
	        );
	    }

	    // 9-3. 문항 ID 검증
	    if (request.getQuestionId() == null
	            || request.getQuestionId() <= 0) {

	        throw new IllegalArgumentException(
	                "문항 ID가 올바르지 않습니다."
	        );
	    }

	    // 9-4. 과목 코드 검증
	    String subjectCode = request.getSubjectCode();

	    if (!"KOR".equals(subjectCode)
	            && !"ENG".equals(subjectCode)
	            && !"MATH".equals(subjectCode)) {

	        throw new IllegalArgumentException(
	                "AI 재풀이를 지원하지 않는 과목입니다."
	        );
	    }

	    // 9-5. 문제 유형 검증
	    String questionType = request.getQuestionType();

	    if (!"SHORT_ANSWER".equals(questionType)
	            && !"ESSAY".equals(questionType)) {

	        throw new IllegalArgumentException(
	                "AI 재풀이를 지원하지 않는 문제 유형입니다."
	        );
	    }

	    // 9-6. 문제 내용 검증
	    if (request.getQuestionText() == null
	            || request.getQuestionText().isBlank()) {

	        throw new IllegalArgumentException(
	                "문제 내용이 존재하지 않습니다."
	        );
	    }

	    // 9-7. 기존 정답 검증
	    if (request.getCorrectAnswer() == null
	            || request.getCorrectAnswer().isBlank()) {

	        throw new IllegalArgumentException(
	                "기존 정답 정보가 존재하지 않습니다."
	        );
	    }

	    // 9-8. 기존 해설 검증
	    if (request.getExplanation() == null
	            || request.getExplanation().isBlank()) {

	        throw new IllegalArgumentException(
	                "기존 해설 정보가 존재하지 않습니다."
	        );
	    }

	    // 9-9. 학생 답안 검증
	    if (request.getStudentAnswer() == null
	            || request.getStudentAnswer().isBlank()
	            || request.getStudentAnswer().length() > 5000) {

	        throw new IllegalArgumentException(
	                "학생 재풀이 답안이 올바르지 않습니다."
	        );
	    }

	    // 9-10. 학생 풀이 과정 검증
	    if (request.getStudentSolution() != null
	            && request.getStudentSolution().length() > 10000) {

	        throw new IllegalArgumentException(
	                "학생 풀이 과정의 입력 길이가 초과되었습니다."
	        );
	    }
	}
	

	// ========================================
	// 10. AI 재풀이 응답 데이터 검증
	// ========================================
	private void validateRetryResponse(

	        AiRetryGradingRequestDto request,

	        AiRetryGradingResponseDto response

	) {

	    // 10-1. 응답 데이터 존재 여부
	    if (response == null) {

	        throw invalidResponse(
	                "AI 재풀이 채점 응답이 비어 있습니다."
	        );
	    }

	    // 10-2. 오답노트 ID 일치 여부
	    if (!Objects.equals(
	            request.getWrongNoteId(),
	            response.getWrongNoteId()
	    )) {

	        throw invalidResponse(
	                "AI 재풀이 응답의 오답노트 ID가 "
	                + "일치하지 않습니다."
	        );
	    }

	    // 10-3. 문항 ID 일치 여부
	    if (!Objects.equals(
	            request.getQuestionId(),
	            response.getQuestionId()
	    )) {

	        throw invalidResponse(
	                "AI 재풀이 응답의 문항 ID가 "
	                + "일치하지 않습니다."
	        );
	    }

	    // 10-4. 개별 채점 결과 조회
	    AiRetryGradingResultDto result =
	            response.getResult();

	    if (result == null) {

	        throw invalidResponse(
	                "AI 재풀이 채점 결과가 존재하지 않습니다."
	        );
	    }

	    // 10-5. 채점 상태 검증
	    String status = result.getStatus();

	    if (!"SUCCESS".equals(status)
	            && !"UNGRADABLE".equals(status)
	            && !"FAILED".equals(status)) {

	        throw invalidResponse(
	                "올바르지 않은 AI 재풀이 채점 상태입니다."
	        );
	    }

	    // 10-6. 성공 여부 일관성 검증
	    boolean expectedSuccess =
	            "SUCCESS".equals(status);

	    if (!Objects.equals(
	            expectedSuccess,
	            response.getSuccess()
	    )) {

	        throw invalidResponse(
	                "AI 재풀이 채점 성공 여부가 "
	                + "결과 상태와 일치하지 않습니다."
	        );
	    }

	    // 10-7. 정상 채점 결과 검증
	    if ("SUCCESS".equals(status)) {

	        if (result.getIsCorrect() == null
	                || result.getFeedback() == null
	                || result.getFeedback().isBlank()
	                || result.getFailureReason() != null) {

	            throw invalidResponse(
	                    "정상 AI 재풀이 채점 결과의 "
	                    + "필수 데이터가 올바르지 않습니다."
	            );
	        }

	    } else {

	        // 10-8. 채점 불가 및 실패 결과 검증
	        if (result.getIsCorrect() != null
	                || result.getFeedback() != null
	                || result.getFailureReason() == null
	                || result.getFailureReason().isBlank()) {

	            throw invalidResponse(
	                    "AI 재풀이 채점 불가 또는 실패 결과가 "
	                    + "올바르지 않습니다."
	            );
	        }
	    }

	    // 10-9. 토큰 사용량 검증
	    AiGradingUsageDto usage =
	            response.getUsage();

	    if (usage == null
	            || usage.getInputTokens() == null
	            || usage.getOutputTokens() == null
	            || usage.getInputTokens() < 0
	            || usage.getOutputTokens() < 0) {

	        throw invalidResponse(
	                "AI 재풀이 토큰 사용량 정보가 "
	                + "올바르지 않습니다."
	        );
	    }

	    // 10-10. 처리 메시지 검증
	    if (response.getMessage() == null
	            || response.getMessage().isBlank()) {

	        throw invalidResponse(
	                "AI 재풀이 처리 메시지가 존재하지 않습니다."
	        );
	    }
	}

}
