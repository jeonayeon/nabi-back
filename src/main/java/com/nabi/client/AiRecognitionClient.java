package com.nabi.client;

import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import com.nabi.dto.recognition.AiRecognitionResponseDto;
import com.nabi.dto.recognition.AiTextRecognitionRequestDto;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class AiRecognitionClient {

    // ========================================
    // 1. 기본 설정
    // ========================================

    private final String aiServerUrl;

    private final RestTemplate restTemplate;
    
    private final ObjectMapper objectMapper;

    private static final Set<String> ALLOWED_SUBJECT_CODES =
            Set.of("KOR", "ENG", "MATH");

    // DB 과목 코드를 AI 서버 과목 코드로 변환
    private String normalizeSubjectCode(String subjectCode) {

        if ("KOREAN".equals(subjectCode)) {
            return "KOR";
        }

        if ("ENGLISH".equals(subjectCode)) {
            return "ENG";
        }

        return subjectCode;
    }

    private static final Set<String> ALLOWED_MEDIA_TYPES =
            Set.of(
                "image/jpeg",
                "image/png",
                "application/pdf"
            );

    // 직접 입력 최대 허용 글자 수
    private static final int MAX_TEXT_LENGTH = 20000;

    // ========================================
    // 2. 생성자 및 HTTP 통신 설정
    // ========================================

    public AiRecognitionClient(

    		@Value("${ai.server.url}")
    	    String aiServerUrl,

    	    @Value("${ai.server.connect-timeout}")
    	    int connectTimeout,

    	    @Value("${ai.server.read-timeout}")
    	    int readTimeout,

    	    ObjectMapper objectMapper

    	) {

    	    this.aiServerUrl =
    	            aiServerUrl.replaceAll("/+$", "");

    	    this.objectMapper = objectMapper;

    	    SimpleClientHttpRequestFactory factory =
    	            new SimpleClientHttpRequestFactory();

    	    // 서버 연결 제한 시간
    	    factory.setConnectTimeout(connectTimeout);

    	    // 응답 대기 제한 시간
    	    factory.setReadTimeout(readTimeout);

    	    this.restTemplate = new RestTemplate(factory);
    	}


    // ========================================
    // 3. FastAPI 문제 인식 요청
    // ========================================

    public AiRecognitionResponseDto recognize(

        Path filePath,
        String mediaType,
        String subjectCode,
        int maxQuestions

    ) {

    	// AI 서버용 과목 코드 변환
    	subjectCode = normalizeSubjectCode(subjectCode);

    	// 3-1. 요청 데이터 검증
    	validateRequest(
    	    filePath,
    	    mediaType,
    	    subjectCode,
    	    maxQuestions
    	);


        // 3-2. FastAPI 요청 URL
        String url =
                aiServerUrl + "/api/recognition";


        // 3-3. 원본 파일 객체 생성
        FileSystemResource fileResource =
                new FileSystemResource(filePath);


        // 3-4. 파일 Content-Type 설정
        HttpHeaders fileHeaders = new HttpHeaders();

        fileHeaders.setContentType(
            MediaType.parseMediaType(mediaType)
        );

        HttpEntity<FileSystemResource> filePart =
                new HttpEntity<>(
                    fileResource,
                    fileHeaders
                );


        // 3-5. multipart/form-data 생성
        MultiValueMap<String, Object> body =
                new LinkedMultiValueMap<>();

        body.add("file", filePart);
        body.add("subjectCode", subjectCode);
        body.add(
            "maxQuestions",
            String.valueOf(maxQuestions)
        );


        // 3-6. HTTP 요청 헤더 생성
        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(
            MediaType.MULTIPART_FORM_DATA
        );

        headers.setAccept(
            java.util.Collections.singletonList(
                MediaType.APPLICATION_JSON
            )
        );


        // 3-7. HTTP 요청 객체 생성
        HttpEntity<MultiValueMap<String, Object>>
                requestEntity =
                    new HttpEntity<>(body, headers);


        try {

            log.info(
                "AI 문제 인식 요청 - subjectCode: {}, maxQuestions: {}",
                subjectCode,
                maxQuestions
            );


            // 3-8. FastAPI HTTP POST 요청
            ResponseEntity<AiRecognitionResponseDto>
                    response = restTemplate.exchange(

                        url,
                        HttpMethod.POST,
                        requestEntity,
                        AiRecognitionResponseDto.class

                    );


            // 3-9. JSON 응답 DTO 변환 결과
            AiRecognitionResponseDto result =
                    response.getBody();


            // 3-10. 응답 데이터 검증
            validateResponse(
                result,
                maxQuestions
            );


            log.info(
                "AI 문제 인식 성공 - questionCount: {}, reviewCount: {}",
                result.getQuestionCount(),
                result.getReviewCount()
            );


            // 3-11. 최종 결과 반환
            return result;


        } catch (ResourceAccessException e) {

            log.error("FastAPI 서버 연결 또는 응답 오류");

            throw new IllegalStateException(
                "AI 서버에 연결할 수 없거나 응답 시간이 초과되었습니다.",
                e
            );


        } catch (RestClientResponseException e) {

            log.error(
                "FastAPI HTTP 요청 실패 - status: {}",
                e.getRawStatusCode()
            );

            throw new IllegalStateException(
                "AI 서버에서 문제 인식 요청을 처리하지 못했습니다.",
                e
            );


        } catch (RestClientException e) {

            log.error("FastAPI HTTP 통신 또는 응답 변환 실패");

            throw new IllegalStateException(
                "AI 서버의 응답을 처리할 수 없습니다.",
                e
            );

        }
    }


	 // ========================================
	 // 3-1. FastAPI 직접 입력 문제 인식 요청
	 // ========================================
	
	 public AiRecognitionResponseDto recognizeText(
	
	     String problemText,
	     String subjectCode,
	     int maxQuestions
	
	 ) {
	
		// AI 서버용 과목 코드 변환
		 subjectCode = normalizeSubjectCode(subjectCode);

		 // 1. 직접 입력 요청 데이터 검증
		 validateTextRequest(
		     problemText,
		     subjectCode,
		     maxQuestions
		 );
	
	
	     // 2. FastAPI 직접 입력 인식 URL
	     String url =
	             aiServerUrl + "/api/recognition/text";
	
	
	     // 3. 직접 입력 요청 DTO 생성
	     AiTextRecognitionRequestDto body =
	             AiTextRecognitionRequestDto.builder()
	
	                 .problemText(problemText)
	
	                 .subjectCode(subjectCode)
	
	                 .maxQuestions(maxQuestions)
	
	                 .build();
	
	
	     // 4. HTTP 요청 헤더 생성
	     HttpHeaders headers = new HttpHeaders();
	
	     headers.setContentType(
	         MediaType.APPLICATION_JSON
	     );
	
	     headers.setAccept(
	         java.util.Collections.singletonList(
	             MediaType.APPLICATION_JSON
	         )
	     );
	
	
	     // 5. HTTP 요청 객체 생성
	     HttpEntity<AiTextRecognitionRequestDto>
	             requestEntity =
	                 new HttpEntity<>(
	                     body,
	                     headers
	                 );
	
	
	     try {
	
	         // 6. AI 인식 요청 로그
	         log.info(
	             "AI 직접 입력 인식 요청 - "
	             + "subjectCode: {}, textLength: {}, maxQuestions: {}",
	
	             subjectCode,
	
	             problemText.codePointCount(
	                 0,
	                 problemText.length()
	             ),
	
	             maxQuestions
	         );
	
	
	         // 7. FastAPI HTTP POST 요청
	         ResponseEntity<AiRecognitionResponseDto>
	                 response = restTemplate.exchange(
	
	                     url,
	
	                     HttpMethod.POST,
	
	                     requestEntity,
	
	                     AiRecognitionResponseDto.class
	
	                 );
	
	
	         // 8. JSON 응답 DTO 변환 결과
	         AiRecognitionResponseDto result =
	                 response.getBody();
	
	
	         // 9. 기존 공통 응답 데이터 검증
	         validateResponse(
	
	             result,
	
	             maxQuestions
	         );
	
	
	         // 10. 직접 입력 전용 응답 검증
	         validateTextResponse(result);
	
	
	         // 11. AI 인식 성공 로그
	         log.info(
	
	             "AI 직접 입력 인식 성공 - "
	             + "questionCount: {}, reviewCount: {}",
	
	             result.getQuestionCount(),
	
	             result.getReviewCount()
	         );
	
	
	         // 12. 최종 결과 반환
	         return result;
	
	
	     } catch (ResourceAccessException e) {
	
	         log.error(
	             "FastAPI 직접 입력 인식 서버 연결 또는 응답 오류"
	         );
	
	         throw new IllegalStateException(
	
	             "AI 서버에 연결할 수 없거나 응답 시간이 초과되었습니다.",
	
	             e
	         );
	
	
	     } catch (RestClientResponseException e) {
	
	         log.error(
	
	             "FastAPI 직접 입력 인식 HTTP 요청 실패 - status: {}",
	
	             e.getRawStatusCode()
	         );
	
	         throw new IllegalStateException(
	
	             "AI 서버에서 직접 입력 문제 인식 요청을 처리하지 못했습니다.",
	
	             e
	         );
	
	
	     } catch (RestClientException e) {
	
	         log.error(
	             "FastAPI 직접 입력 인식 HTTP 통신 또는 응답 변환 실패"
	         );
	
	         throw new IllegalStateException(
	
	             "AI 서버의 직접 입력 인식 응답을 처리할 수 없습니다.",
	
	             e
	         );
	
	     }
	 }


    // ========================================
    // 4. 요청 데이터 검증
    // ========================================

    private void validateRequest(

        Path filePath,
        String mediaType,
        String subjectCode,
        int maxQuestions

    ) {

        // 원본 파일 존재 여부
        if (
            filePath == null
            || !Files.isRegularFile(filePath)
            || !Files.isReadable(filePath)
        ) {

            throw new IllegalArgumentException(
                "인식할 원본 파일이 존재하지 않습니다."
            );
        }


        // 파일 유형 검증
        if (
            mediaType == null
            || !ALLOWED_MEDIA_TYPES.contains(mediaType)
        ) {

            throw new IllegalArgumentException(
                "지원하지 않는 파일 유형입니다."
            );
        }


        // 과목 코드 검증
        if (
            subjectCode == null
            || !ALLOWED_SUBJECT_CODES.contains(subjectCode)
        ) {

            throw new IllegalArgumentException(
                "지원하지 않는 과목 코드입니다."
            );
        }


        // 최대 인식 문항 수 검증
        if (maxQuestions < 1 || maxQuestions > 150) {

            throw new IllegalArgumentException(
                "최대 인식 가능 문항 수가 올바르지 않습니다."
            );
        }

    }


	 // ========================================
	 // 4-1. 직접 입력 요청 데이터 검증
	 // ========================================
	
	 private void validateTextRequest(
	
	     String problemText,
	     String subjectCode,
	     int maxQuestions
	
	 ) {
	
	     // 1. 직접 입력 원본 존재 여부 검증
	     if (
	
	         problemText == null
	
	         || problemText.isBlank()
	
	     ) {
	
	         throw new IllegalArgumentException(
	             "문제 내용을 직접 입력해 주세요."
	         );
	
	     }
	
	
	     // 2. 최대 입력 글자 수 검증
	     int textLength = problemText.codePointCount(
	
	         0,
	
	         problemText.length()
	
	     );
	
	     if (textLength > MAX_TEXT_LENGTH) {
	
	         throw new IllegalArgumentException(
	             "직접 입력 내용은 20,000자를 초과할 수 없습니다."
	         );
	
	     }
	
	
	     // 3. 과목 코드 검증
	     if (
	
	         subjectCode == null
	
	         || !ALLOWED_SUBJECT_CODES.contains(subjectCode)
	
	     ) {
	
	         throw new IllegalArgumentException(
	             "지원하지 않는 과목 코드입니다."
	         );
	
	     }
	
	
	     // 4. 최대 인식 문항 수 검증
	     if (
	
	         maxQuestions < 1
	
	         || maxQuestions > 150
	
	     ) {
	
	         throw new IllegalArgumentException(
	             "최대 인식 가능 문항 수가 올바르지 않습니다."
	         );
	
	     }
	
	 }


    // ========================================
    // 5. AI 응답 데이터 검증
    // ========================================

    private void validateResponse(

        AiRecognitionResponseDto result,
        int maxQuestions

    ) {

        // 응답 존재 여부
        if (result == null) {

            throw new IllegalStateException(
                "AI 인식 응답이 비어 있습니다."
            );
        }


        // 인식 성공 여부
        if (!Boolean.TRUE.equals(result.getSuccess())) {

            throw new IllegalStateException(
                "AI 문제 인식에 실패했습니다."
            );
        }


        // 문항 목록 확인
        if (
            result.getQuestions() == null
            || result.getQuestions().isEmpty()
        ) {

            throw new IllegalStateException(
                "AI 인식 문항이 존재하지 않습니다."
            );
        }


        // 문항별 기본 데이터 검증
        for (var question : result.getQuestions()) {

            if (
                question == null
                || question.getQuestionNo() == null
                || question.getQuestionNo().isBlank()
                || question.getQuestionText() == null
                || question.getQuestionText().isBlank()
                || question.getSortNo() == null
                || question.getSortNo() < 1
            ) {

                throw new IllegalStateException(
                    "AI 문항의 필수 데이터가 누락되었습니다."
                );
            }
        }


        // GROUP을 제외한 실제 문항 수
        long actualQuestionCount =
                result.getQuestions()
                      .stream()
                      .filter(question ->
                          !"GROUP".equals(
                              question.getQuestionType()
                          )
                      )
                      .count();


        // 실제 문항 수 검증
        if (
            actualQuestionCount == 0
            || actualQuestionCount > maxQuestions
        ) {

            throw new IllegalStateException(
                "AI 인식 문항 수가 허용 범위를 벗어났습니다."
            );
        }


        // 응답 문항 수와 실제 문항 수 비교
        if (
            result.getQuestionCount() == null
            || result.getQuestionCount().longValue()
                != actualQuestionCount
        ) {

            throw new IllegalStateException(
                "AI 인식 문항 수가 일치하지 않습니다."
            );
        }


        // 확인 필요 문항 수 검증
        long actualReviewCount =
                result.getQuestions()
                      .stream()
                      .filter(question ->
                          !"GROUP".equals(
                              question.getQuestionType()
                          )
                          && Boolean.TRUE.equals(
                              question.getNeedsReview()
                          )
                      )
                      .count();

        if (
            result.getReviewCount() == null
            || result.getReviewCount().longValue()
                != actualReviewCount
        ) {

            throw new IllegalStateException(
                "AI 확인 필요 문항 수가 일치하지 않습니다."
            );
        }


        // API 사용량 검증
        if (result.getUsage() == null) {

            throw new IllegalStateException(
                "AI API 사용량 정보가 누락되었습니다."
            );
        }

    }
    
	 // ========================================
	 // 6. FastAPI 개별 문항 재검사 요청
	 // ========================================
	
	 public AiRecognitionResponseDto retryRecognition(
	
	     Path filePath,
	
	     String mediaType,
	
	     String subjectCode,
	
	     String questionNo,
	
	     Map<String, Object> previousQuestion
	
	 ) {
	
		// AI 서버용 과목 코드 변환
		 subjectCode = normalizeSubjectCode(subjectCode);

		 // 6-1. 기존 요청 데이터 검증 메서드 재사용
		 validateRequest(
		     filePath,
		     mediaType,
		     subjectCode,
		     1
		 );
	
	
	     // 6-2. 재검사 대상 문항 번호 검증
	     if (
	         questionNo == null
	         || questionNo.isBlank()
	     ) {
	
	         throw new IllegalArgumentException(
	             "재검사 대상 문항 번호가 필요합니다."
	         );
	     }
	
	     questionNo = questionNo.trim();
	
	
	     // 6-3. 기존 문항 정보 검증
	     if (
	         previousQuestion == null
	         || previousQuestion.isEmpty()
	     ) {
	
	         throw new IllegalArgumentException(
	             "기존 문항 정보가 존재하지 않습니다."
	         );
	     }
	
	
	     // 기존 문항 번호 일치 여부 검증
	     if (!questionNo.equals(
	         previousQuestion.get("questionNo")
	     )) {
	
	         throw new IllegalArgumentException(
	             "재검사 대상 문항 번호가 일치하지 않습니다."
	         );
	     }
	
	
	     // GROUP 유형 재검사 방지
	     if ("GROUP".equals(
	         previousQuestion.get("questionType")
	     )) {
	
	         throw new IllegalArgumentException(
	             "공통 지문은 개별 문항 재검사 대상이 아닙니다."
	         );
	     }
	
	
	     // 6-4. 기존 문항 정보 JSON 변환
	     String previousQuestionJson;
	
	     try {
	
	         previousQuestionJson =
	                 objectMapper.writeValueAsString(
	                     previousQuestion
	                 );
	
	     } catch (JsonProcessingException e) {
	
	         throw new IllegalStateException(
	             "기존 문항 정보를 JSON으로 변환하지 못했습니다.",
	             e
	         );
	     }
	
	
	     // 6-5. FastAPI 재검사 URL
	     String url =
	             aiServerUrl + "/api/recognition/retry";
	
	
	     // 6-6. 원본 파일 객체 생성
	     FileSystemResource fileResource =
	             new FileSystemResource(filePath);
	
	
	     // 6-7. 파일 Content-Type 설정
	     HttpHeaders fileHeaders = new HttpHeaders();
	
	     fileHeaders.setContentType(
	         MediaType.parseMediaType(mediaType)
	     );
	
	     HttpEntity<FileSystemResource> filePart =
	             new HttpEntity<>(
	                 fileResource,
	                 fileHeaders
	             );
	
	
	     // 6-8. multipart/form-data 생성
	     MultiValueMap<String, Object> body =
	             new LinkedMultiValueMap<>();
	
	     body.add("file", filePart);
	
	     body.add("subject_code", subjectCode);
	
	     body.add("question_no", questionNo);
	
	     body.add(
	         "previous_question",
	         previousQuestionJson
	     );
	
	
	     // 6-9. HTTP 요청 헤더 생성
	     HttpHeaders headers = new HttpHeaders();
	
	     headers.setContentType(
	         MediaType.MULTIPART_FORM_DATA
	     );
	
	     headers.setAccept(
	         java.util.Collections.singletonList(
	             MediaType.APPLICATION_JSON
	         )
	     );
	
	
	     // 6-10. HTTP 요청 객체 생성
	     HttpEntity<MultiValueMap<String, Object>>
	             requestEntity =
	                 new HttpEntity<>(body, headers);
	
	
	     try {
	
	         log.info(
	             "AI 문항 재검사 요청 - subjectCode: {}, questionNo: {}",
	             subjectCode,
	             questionNo
	         );
	
	
	         // 6-11. FastAPI 재검사 HTTP POST 요청
	         ResponseEntity<AiRecognitionResponseDto>
	                 response = restTemplate.exchange(
	
	                     url,
	
	                     HttpMethod.POST,
	
	                     requestEntity,
	
	                     AiRecognitionResponseDto.class
	
	                 );
	
	
	         // 6-12. JSON 응답 DTO 변환
	         AiRecognitionResponseDto result =
	                 response.getBody();
	
	
	         // 6-13. 기존 응답 검증 메서드 재사용
	         validateResponse(
	             result,
	             1
	         );
	
	
	         // 6-14. 재검사 전용 응답 검증
	         validateRetryResponse(
	
	             result,
	
	             questionNo,
	
	             previousQuestion
	
	         );
	
	
	         log.info(
	             "AI 문항 재검사 완료 - questionNo: {}, reviewCount: {}",
	             questionNo,
	             result.getReviewCount()
	         );
	
	
	         // 6-15. 최종 재검사 결과 반환
	         return result;
	
	
	     } catch (ResourceAccessException e) {
	
	         log.error(
	             "FastAPI 재검사 서버 연결 또는 응답 오류"
	         );
	
	         throw new IllegalStateException(
	             "AI 서버에 연결할 수 없거나 재검사 시간이 초과되었습니다.",
	             e
	         );
	
	
	     } catch (RestClientResponseException e) {
	
	         log.error(
	             "FastAPI 재검사 HTTP 요청 실패 - status: {}",
	             e.getRawStatusCode()
	         );
	
	         throw new IllegalStateException(
	             "AI 서버에서 문항 재검사 요청을 처리하지 못했습니다.",
	             e
	         );
	
	
	     } catch (RestClientException e) {
	
	         log.error(
	             "FastAPI 재검사 HTTP 통신 또는 응답 변환 실패"
	         );
	
	         throw new IllegalStateException(
	             "AI 재검사 응답을 처리할 수 없습니다.",
	             e
	         );
	     }
	 }
	 
	// ========================================
	// 7. 재검사 응답 데이터 검증
	// ========================================

	private void validateRetryResponse(

	    AiRecognitionResponseDto result,

	    String questionNo,

	    Map<String, Object> previousQuestion

	) {

	    // 7-1. 반환 문항 수 검증
	    if (result.getQuestions().size() != 1) {

	        throw new IllegalStateException(
	            "재검사 결과는 반드시 한 문항이어야 합니다."
	        );
	    }


	    // 7-2. 재검사 결과 문항 조회
	    var question =
	            result.getQuestions().get(0);


	    // 7-3. GROUP 유형 반환 방지
	    if ("GROUP".equals(
	        question.getQuestionType()
	    )) {

	        throw new IllegalStateException(
	            "공통 지문은 재검사 결과로 반환할 수 없습니다."
	        );
	    }


	    // 7-4. 기존 문항 번호 일치 여부
	    if (!questionNo.equals(
	        question.getQuestionNo()
	    )) {

	        throw new IllegalStateException(
	            "재검사 결과의 문항 번호가 일치하지 않습니다."
	        );
	    }


	    // 7-5. 기존 문항 페이지 정보 조회
	    Object previousRegion =
	            previousQuestion.get("imageRegion");


	    if (previousRegion instanceof Map) {

	        Map<?, ?> region =
	                (Map<?, ?>) previousRegion;

	        Object previousPage =
	                region.get("page");


	        // 기존 페이지 정보가 있는 경우 검증
	        if (previousPage != null) {

	            if (
	                question.getImageRegion() == null

	                || question.getImageRegion().getPage() == null

	                || !String.valueOf(previousPage).equals(
	                    String.valueOf(
	                        question.getImageRegion().getPage()
	                    )
	                )
	            ) {

	                throw new IllegalStateException(
	                    "재검사 결과의 페이지 번호가 일치하지 않습니다."
	                );
	            }
	        }
	    }
	}
	

	// ========================================
	// 8. 직접 입력 전용 응답 데이터 검증
	// ========================================

	private void validateTextResponse(

	    AiRecognitionResponseDto result

	) {

	    // 8-1. 문항 번호 중복 확인용 Set
	    Set<String> questionNos =
	            new java.util.HashSet<>();

	    // 8-2. 상위 문항 번호 확인용 Set
	    Set<String> groupQuestionNos =
	            new java.util.HashSet<>();

	    // 8-3. 문항 순서 검증
	    int expectedSortNo = 1;


	    // 8-4. 개별 문항 검증
	    for (var question : result.getQuestions()) {

	        // 이미지 원본 위치 검증
	        if (question.getImageRegion() != null) {

	            throw new IllegalStateException(
	                "직접 입력 문항에는 이미지 위치 정보가 존재할 수 없습니다."
	            );

	        }


	        // 문항 번호 중복 검증
	        if (!questionNos.add(question.getQuestionNo())) {

	            throw new IllegalStateException(
	                "중복된 직접 입력 문항 번호가 존재합니다."
	            );

	        }


	        // 문항 정렬 순서 검증
	        if (question.getSortNo() != expectedSortNo) {

	            throw new IllegalStateException(
	                "직접 입력 문항의 정렬 순서가 올바르지 않습니다."
	            );

	        }

	        expectedSortNo++;


	        // 문제 유형 검증
	        String questionType =
	                question.getQuestionType();

	        if (

	            questionType == null

	            || !Set.of(

	                "MULTIPLE_CHOICE",
	                "SHORT_ANSWER",
	                "ESSAY",
	                "GROUP",
	                "UNKNOWN"

	            ).contains(questionType)

	        ) {

	            throw new IllegalStateException(
	                "직접 입력 문제 유형이 올바르지 않습니다."
	            );

	        }


	        // 상위 문항 연결 검증
	        String parentQuestionNo =
	                question.getParentQuestionNo();

	        if (

	            parentQuestionNo != null

	            && !groupQuestionNos.contains(parentQuestionNo)

	        ) {

	            throw new IllegalStateException(
	                "직접 입력 문항의 상위 문항 연결이 올바르지 않습니다."
	            );

	        }


	        // GROUP 문항 번호 등록
	        if ("GROUP".equals(questionType)) {

	            groupQuestionNos.add(
	                question.getQuestionNo()
	            );

	        }

	    }

	}


}