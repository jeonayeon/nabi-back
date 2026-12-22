package com.nabi.service.membership;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.Card;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

@Component
public class TossGateway {
    private static final String HOST = "https://api.tosspayments.com";
    private static final String PREFIX = "toss-test:v1:";
    private final Environment env;
    private final ObjectMapper json;
    private final SecureRandom random = new SecureRandom();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();

    public TossGateway(Environment env, ObjectMapper json) {
        this.env = env;
        this.json = json;
    }

    private String secret() {
        return env.getProperty("payment.toss.secret-key", "");
    }

    private byte[] key() {
        return Base64.getDecoder().decode(env.getProperty("TOSS_BILLING_ENCRYPTION_KEY", ""));
    }

    public boolean enabled(Long member) {
        try {
            String allowedMembers =
                    env.getProperty("TOSS_TEST_MEMBER_IDS", "").trim();

            return member != null
                    && "TEST".equals(env.getProperty("payment.toss.mode"))
                    && HOST.equals(env.getProperty("payment.toss.base-url"))
                    && secret().matches("test_sk_[a-zA-Z0-9_-]{12,}")
                    && !secret().contains("live_")
                    && key().length == 32
                    && (
                        "ALL".equalsIgnoreCase(allowedMembers)
                        || Arrays.stream(allowedMembers.split(","))
                            .anyMatch(id -> member.toString().equals(id.trim()))
                    );

        } catch (RuntimeException invalid) {
            return false;
        }
    }

    void require(Long member) {
        if (!enabled(member)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "테스트 결제를 이용할 수 없습니다.");
    }

    static boolean isTestCard(Card card) {
        return card != null && card.isTossTest();
    }

    // 버전과 소유자를 인증 데이터에 포함한다. 암호문 외에는 DB에 키를 남기지 않는다.
    String protect(Long member, String value, boolean encrypt) {
        require(member);
        try {
            byte[] nonce = new byte[12];
            byte[] input;
            if (encrypt) {
                random.nextBytes(nonce);
                input = value.getBytes(StandardCharsets.UTF_8);
            } else {
                String[] parts = value.substring(PREFIX.length()).split(":");
                nonce = Base64.getDecoder().decode(parts[0]);
                input = Base64.getDecoder().decode(parts[1]);
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD((PREFIX + member).getBytes(StandardCharsets.UTF_8));
            byte[] result = cipher.doFinal(input);
            return encrypt ? PREFIX + Base64.getEncoder().encodeToString(nonce) + ":"
                    + Base64.getEncoder().encodeToString(result) : new String(result, StandardCharsets.UTF_8);
        } catch (Exception invalid) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "결제 수단을 확인해 주세요.");
        }
    }

    JsonNode issue(Long member, String customer, String auth) {
        return send(member, "/billing/authorizations/issue",
                Map.of("customerKey", customer, "authKey", auth), null);
    }

    JsonNode charge(Long member, String billing, String customer, String order, int amount, String name) {
        return send(member, "/billing/" + segment(billing), Map.of("customerKey", customer,
                "orderId", order, "amount", amount, "orderName", name), order);
    }

    JsonNode lookup(Long member, String order) {
        return send(member, "/payments/orders/" + segment(order), null, null);
    }

    JsonNode cancel(Long member, String payment, String order) {
        return send(member, "/payments/" + segment(payment) + "/cancel",
                Map.of("cancelReason", "테스트 이용권 전액 취소"), "cancel-" + order);
    }

    private String segment(String value) {
        return org.springframework.web.util.UriUtils.encode(value, StandardCharsets.UTF_8);
    }

    public static class Declined extends RuntimeException {}

    // 오류 본문, 요청 URL, 인증 헤더는 예외나 로그로 전달하지 않는다.
    private JsonNode send(Long member, String path, Map<String, Object> body, String idem) {
        require(member);
        try {
            String basic = Base64.getEncoder().encodeToString((secret() + ":").getBytes(StandardCharsets.UTF_8));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(HOST + "/v1" + path))
                    .timeout(Duration.ofSeconds(65)).header("Authorization", "Basic " + basic);
            if (idem != null) request.header("Idempotency-Key", idem);
            if (body != null) request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            JsonNode result = json.readTree(response.body());
            if (response.statusCode() == 200 && result != null && result.isObject()) return result;
            if (response.statusCode() >= 400 && response.statusCode() < 500 && result != null
                    && java.util.Set.of("REJECT_CARD_COMPANY", "NOT_AVAILABLE_PAYMENT",
                    "EXCEED_MAX_CARD_INSTALLMENT_PLAN", "INVALID_CARD_NUMBER",
                    "REJECT_CARD_PAYMENT", "EXCEED_MAX_AMOUNT", "NOT_SUPPORTED_CARD_TYPE",
                    "UNAUTHORIZED_KEY", "INCORRECT_BASIC_AUTH_FORMAT", "INVALID_REQUIRED_PARAM",
                    "REFUND_REJECTED", "EXCEED_MAX_REFUND_DUE", "NOT_CANCELABLE_PAYMENT").contains(result.path("code").asText())) {
                throw new Declined();
            }
        } catch (Declined declined) {
            throw declined;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // 통신 오류는 미승인으로 단정하지 않는다.
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "토스 결제 결과를 확인할 수 없습니다.");
    }
}
