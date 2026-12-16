
package com.nabi.client;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.leveltest.LevelTestGenerateRequestDto;
import com.nabi.dto.leveltest.LevelTestGenerateResponseDto;
import com.nabi.dto.leveltest.LevelTestGenerateResponseDto.GeneratedQuestion;
import com.nabi.dto.leveltest.LevelTestGenerateResponseDto.Choice;

import com.nabi.dto.leveltest.LevelTestAnalysisRequestDto;
import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class AiLevelTestClient {

    private final RestTemplate restTemplate;

    private final String generateUrl;

    private static final int QUESTION_COUNT = 15;

    private static final Set<String> VALID_CHOICES =
            Set.of("1", "2", "3", "4", "5");

    private static final Map<Integer, Integer> DIFFICULTY_COUNTS =
            Map.of(1, 5, 2, 6, 3, 4);
    
    // AI 종합 분석 서버 설정
    @Value("${ai.server.url}")
    private String analysisServerUrl;

    @Value("${ai.level-test.connect-timeout:5000}")
    private int analysisConnectTimeout;

    @Value("${ai.level-test.read-timeout:800000}")
    private int analysisReadTimeout;


    // ========================================
    // 1. AI Client 초기화
    // ========================================

    public AiLevelTestClient(

            @Value("${ai.server.url}")
            String aiServerUrl,

            @Value("${ai.level-test.connect-timeout:5000}")
            int connectTimeout,

            @Value("${ai.level-test.read-timeout:800000}")
            int readTimeout

    ) {

        this.generateUrl =
                aiServerUrl.replaceAll("/+$", "")
                + "/level-test/generate";

        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(connectTimeout);

        factory.setReadTimeout(readTimeout);

        this.restTemplate = new RestTemplate(factory);
    }


    // ========================================
    // 2. Python 문제 생성 API 호출
    // ========================================

    public LevelTestGenerateResponseDto generate(
            LevelTestGenerateRequestDto request
    ) {

        if (request == null) {

            throw new IllegalArgumentException(
                    "문제 생성 요청 정보가 없습니다."
            );
        }

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(
                MediaType.APPLICATION_JSON
        );

        headers.setAccept(
                List.of(MediaType.APPLICATION_JSON)
        );

        HttpEntity<LevelTestGenerateRequestDto> httpEntity =
                new HttpEntity<>(request, headers);

        long startedAt = System.currentTimeMillis();

        try {

            log.info(
                    "레벨테스트 AI 생성 요청: "
                    + "grade={}, subject={}, questionCount={}",
                    request.getGradeLevel(),
                    request.getSubjectCode(),
                    request.getQuestionCount()
            );

            ResponseEntity<LevelTestGenerateResponseDto> response =
                    restTemplate.postForEntity(
                            generateUrl,
                            httpEntity,
                            LevelTestGenerateResponseDto.class
                    );

            LevelTestGenerateResponseDto result =
                    response.getBody();

            validateResponse(request, result);

            log.info(
                    "레벨테스트 AI 생성 완료: "
                    + "subject={}, questionCount={}, elapsedMs={}",
                    result.getSubjectCode(),
                    result.getQuestionCount(),
                    System.currentTimeMillis() - startedAt
            );

            return result;

        } catch (ResourceAccessException e) {

            log.error(
                    "레벨테스트 AI 연결 또는 응답 오류: {}",
                    e.getClass().getSimpleName()
            );

            throw new ResponseStatusException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "AI 문제 생성 응답 시간이 초과되었습니다.",
                    e
            );

        } catch (HttpStatusCodeException e) {

            log.error(
                    "레벨테스트 AI 응답 오류: status={}",
                    e.getStatusCode()
            );

            HttpStatus status =
                    e.getStatusCode() == HttpStatus.GATEWAY_TIMEOUT
                    ? HttpStatus.GATEWAY_TIMEOUT
                    : HttpStatus.BAD_GATEWAY;

            throw new ResponseStatusException(
                    status,
                    "AI 문제 생성 서버에서 오류가 발생했습니다.",
                    e
            );

        } catch (RestClientException e) {

            log.error(
                    "레벨테스트 AI 호출 실패: {}",
                    e.getClass().getSimpleName()
            );

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "AI 문제 생성 서버와 통신하지 못했습니다.",
                    e
            );
        }
    }


    // ========================================
    // 3. AI 생성 응답 전체 검증
    // ========================================

    private void validateResponse(
            LevelTestGenerateRequestDto request,
            LevelTestGenerateResponseDto response
    ) {

        if (response == null
                || !Boolean.TRUE.equals(response.getSuccess())) {

            throw invalidResponse(
                    "AI 문제 생성에 실패했습니다."
            );
        }

        if (!Objects.equals(
                    request.getGradeLevel(),
                    response.getGradeLevel()
                )
                || !Objects.equals(
                    request.getSubjectCode(),
                    response.getSubjectCode()
                )) {

            throw invalidResponse(
                    "요청 조건과 생성 결과가 일치하지 않습니다."
            );
        }

        if (!Objects.equals(
                    QUESTION_COUNT,
                    response.getQuestionCount()
                )
                || response.getQuestions() == null
                || response.getQuestions().size() != QUESTION_COUNT) {

            throw invalidResponse(
                    "생성된 문항 수가 15개가 아닙니다."
            );
        }

        Map<Integer, Integer> difficultyCounts =
                new HashMap<>();

        Set<List<String>> questionKeys =
                new HashSet<>();

        for (GeneratedQuestion question : response.getQuestions()) {

            validateSingleQuestion(question);

            difficultyCounts.merge(
                    question.getDifficulty(),
                    1,
                    Integer::sum
            );

            List<String> questionKey = List.of(
                    normalizeText(question.getPassage()),
                    normalizeText(question.getQuestionText())
            );

            if (!questionKeys.add(questionKey)) {

                throw invalidResponse(
                        "중복된 생성 문제가 존재합니다."
                );
            }
        }

        if (!DIFFICULTY_COUNTS.equals(difficultyCounts)) {

            throw invalidResponse(
                    "난이도별 문항 수가 일치하지 않습니다."
            );
        }
    }


    // ========================================
    // 4. 개별 생성 문항 검증
    // ========================================

    private void validateSingleQuestion(
            GeneratedQuestion question
    ) {

        if (question == null
                || isBlank(question.getUnitName())
                || isBlank(question.getQuestionText())
                || isBlank(question.getCorrectAnswer())
                || isBlank(question.getExplanation())) {

            throw invalidResponse(
                    "생성 문항의 필수 정보가 누락되었습니다."
            );
        }

        if (!"MULTIPLE_CHOICE".equals(
                question.getQuestionType()
        )) {

            throw invalidResponse(
                    "객관식이 아닌 문제가 생성되었습니다."
            );
        }

        if (question.getDifficulty() == null
                || !DIFFICULTY_COUNTS.containsKey(
                        question.getDifficulty()
                )) {

            throw invalidResponse(
                    "문제 난이도가 올바르지 않습니다."
            );
        }

        if (question.getChoices() == null
                || question.getChoices().size() != 5) {

            throw invalidResponse(
                    "객관식 선택지가 5개가 아닙니다."
            );
        }

        Set<String> choiceValues = new HashSet<>();

        Set<String> choiceTexts = new HashSet<>();

        for (Choice choice : question.getChoices()) {

            if (choice == null
                    || isBlank(choice.getValue())
                    || isBlank(choice.getText())) {

                throw invalidResponse(
                        "선택지 정보가 올바르지 않습니다."
                );
            }

            if (!choiceValues.add(choice.getValue())
                    || !choiceTexts.add(
                            normalizeText(choice.getText())
                    )) {

                throw invalidResponse(
                        "중복된 객관식 선택지가 존재합니다."
                );
            }
        }

        if (!VALID_CHOICES.equals(choiceValues)
                || !choiceValues.contains(
                        question.getCorrectAnswer()
                )) {

            throw invalidResponse(
                    "선택지 또는 정답 번호가 올바르지 않습니다."
            );
        }

        // DB 저장 가능 길이 검증
        if (question.getUnitName().length() > 200
                || (question.getTitle() != null
                    && question.getTitle().length() > 200)) {

            throw invalidResponse(
                    "문제 제목 또는 단원명 길이가 초과되었습니다."
            );
        }
    }


    // ========================================
    // 5. 공통 검증 함수
    // ========================================

    private boolean isBlank(String value) {

        return value == null || value.isBlank();
    }

    private String normalizeText(String value) {

        if (value == null) {

            return "";
        }

        return Normalizer.normalize(
                    value,
                    Normalizer.Form.NFKC
                )
                .replaceAll("(?U)\\s+", "")
                .toLowerCase(java.util.Locale.ROOT);
    }

    private ResponseStatusException invalidResponse(
            String message
    ) {

        return new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                message
        );
    }
    

 // ========================================
 // 레벨테스트 AI 종합 학습 분석 요청
 // ========================================

 public LevelTestAnalysisResponseDto analyzeLevelTest(
         LevelTestAnalysisRequestDto request
 ) {

     // 1. AI 분석 API 주소
     String url = analysisServerUrl
             .replaceAll("/+$", "")
             + "/level-test/analyze";


     // 2. 연결 및 응답 대기 시간 설정
     SimpleClientHttpRequestFactory factory =
             new SimpleClientHttpRequestFactory();

     factory.setConnectTimeout(
             analysisConnectTimeout
     );

     factory.setReadTimeout(
             analysisReadTimeout
     );

     RestTemplate analysisRestTemplate =
             new RestTemplate(factory);


     // 3. 요청 헤더 설정
     HttpHeaders headers = new HttpHeaders();

     headers.setContentType(
             MediaType.APPLICATION_JSON
     );


     // 4. 요청 데이터 구성
     HttpEntity<LevelTestAnalysisRequestDto> entity =
             new HttpEntity<>(request, headers);


     // 5. Python AI 서버 호출
     ResponseEntity<LevelTestAnalysisResponseDto> response =
             analysisRestTemplate.postForEntity(
                     url,
                     entity,
                     LevelTestAnalysisResponseDto.class
             );


     // 6. 응답 데이터 확인
     LevelTestAnalysisResponseDto result =
             response.getBody();

     if (result == null
             || !Boolean.TRUE.equals(result.getSuccess())
             || result.getAnalysis() == null) {

         throw new IllegalStateException(
                 "AI 종합 분석 결과가 올바르지 않습니다."
         );
     }


     // 7. 요청 세션과 응답 세션 일치 확인
     if (!request.getSessionId()
             .equals(result.getSessionId())) {

         throw new IllegalStateException(
                 "AI 분석 응답의 세션 ID가 일치하지 않습니다."
         );
     }

     return result;
 }

}
