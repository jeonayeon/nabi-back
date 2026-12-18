package com.nabi.util;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanAiLogService;

/**
 * 플래너 파이썬 서버 호출. 부를 때마다 ai_call_log에 한 줄 남김 (AI를 안 쓴 성공 요청은 남기지 않음)
 * - featureCode: PlanAiFeature의 기능 코드
 * - memberId를 안 넘기면 로그인한 사람으로 기록. 다른 스레드(CompletableFuture)에서는 로그인 정보가 없으니 미리 꺼내서 넘김
 */
@Component
public class PythonClient {

    @Value("${pythonURL}")
    private String pythonUrl;

    @Autowired
    private PlanAiLogService planAiLogService;

    private final RestTemplate restTemplate = new RestTemplate();

    public Map<String, Object> post(String featureCode, String path, Object body) {
        return post(currentMemberId(), featureCode, path, body);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> post(Long memberId, String featureCode, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("application", "json", StandardCharsets.UTF_8));
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);

        long start = System.currentTimeMillis();
        try {
            ResponseEntity<Map> res = restTemplate.postForEntity(pythonUrl + path, entity, Map.class);
            Map<String, Object> result = res.getBody();
            // 파이썬이 AI 실패로 대체값을 준 경우(fallback)도 ERROR로 남김 (응답은 200)
            boolean fallback = result != null && Boolean.TRUE.equals(result.get("fallback"));
            log(memberId, featureCode, res.getHeaders(), start,
                    fallback ? "ERROR" : "SUCCESS", fallback ? "PY_FALLBACK" : null, fallback ? path : null);
            return result;
        } catch (HttpStatusCodeException e) {
            log(memberId, featureCode, e.getResponseHeaders(), start, "ERROR",
                    "HTTP_" + e.getRawStatusCode(), path + " " + e.getResponseBodyAsString());
            throw e;
        } catch (RuntimeException e) {
            log(memberId, featureCode, null, start, "ERROR", e.getClass().getSimpleName(), path + " " + e.getMessage());
            throw e;
        }
    }

    // 로그인 정보를 넘겨주는 실행기: CompletableFuture.supplyAsync(..., PythonClient.withLogin())
    // 그냥 supplyAsync로 부르면 다른 스레드라 currentMemberId()가 null이 됨
    public static Executor withLogin() {
        return new DelegatingSecurityContextExecutor(ForkJoinPool.commonPool());
    }

    // 로그인한 회원 번호. 요청 스레드가 아니거나 로그인 정보가 없으면 null
    public static Long currentMemberId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PrincipalDetails) {
            PrincipalDetails p = (PrincipalDetails) auth.getPrincipal();
            return p.getMember() == null ? null : p.getMember().getMemberId();
        }
        return null;
    }

    // 기록이 실패해도 기능은 계속
    private void log(Long memberId, String featureCode, HttpHeaders h, long start,
            String status, String errorType, String errorMessage) {
        try {
            planAiLogService.save(memberId, featureCode, h, System.currentTimeMillis() - start,
                    status, errorType, errorMessage);
        } catch (Exception e) {
            System.out.println("[AI 기록 실패] " + featureCode + " " + errorType + " - " + e.getMessage());
        }
    }
}
