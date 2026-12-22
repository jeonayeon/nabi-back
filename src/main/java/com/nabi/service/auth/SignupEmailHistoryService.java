package com.nabi.service.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SignupEmailHistoryService {

    private final JdbcTemplate jdbcTemplate;
    private final byte[] secretKey;

    public SignupEmailHistoryService(
            JdbcTemplate jdbcTemplate,
            @Value("${nabi.signup.email-history-secret}")
            String secret) {

        this.jdbcTemplate = jdbcTemplate;
        this.secretKey = Base64.getDecoder().decode(secret);

        if (secretKey.length < 32) {
            throw new IllegalArgumentException(
                    "이메일 이력 비밀키 설정이 올바르지 않습니다.");
        }
    }

    // 이메일 정규화 및 HMAC-SHA256 변환
    private String fingerprint(String email) {

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "이메일이 필요합니다.");
        }

        String normalized =
                email.trim().toLowerCase(Locale.ROOT);

        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(
                    secretKey, "HmacSHA256"));

            byte[] hash = mac.doFinal(
                    normalized.getBytes(
                            StandardCharsets.UTF_8));

            StringBuilder result = new StringBuilder();

            for (byte value : hash) {
                result.append(
                        String.format("%02x", value & 0xff));
            }

            return result.toString();

        } catch (Exception e) {
            throw new IllegalStateException(
                    "이메일 식별값 생성 실패", e);
        }
    }
    
 // 최초 이메일 가입 여부 확인 및 이력 등록
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean claimFirstSignup(String email) {

        String hash = fingerprint(email);

        int inserted = jdbcTemplate.update(
                "INSERT IGNORE INTO signup_email_history "
                + "(email_fingerprint, first_registered_at) "
                + "VALUES (?, NOW(6))",
                hash);

        if (inserted == 1) {
            return true;
        }

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM signup_email_history "
                + "WHERE email_fingerprint = ?",
                Integer.class,
                hash);

        if (count == null || count != 1) {
            throw new IllegalStateException(
                    "이메일 가입 이력 등록 실패");
        }

        return false;
    }
}