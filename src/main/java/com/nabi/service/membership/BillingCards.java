package com.nabi.service.membership;

import com.fasterxml.jackson.databind.JsonNode;
import com.nabi.entity.Card;
import com.nabi.entity.Member;
import com.nabi.entity.MembershipUser;
import com.nabi.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class BillingCards {
    private final MemberRepository members;
    private final CardRepository cards;
    private final MembershipUserRepository subscriptions;
    private final MembershipHistoryRepository history;
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final TossGateway toss;

    static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Seoul")).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    Member lock(Long id) {
        toss.require(id);
        return members.findByIdForUpdate(id).filter(m -> "ACTIVE".equals(m.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
    }

    String customer(Long id) {
        return db.queryForObject("SELECT customer_key FROM toss_test_customer WHERE member_id=?", String.class, id);
    }

    @Transactional
    public Map<String, String> start(Long id) {
        lock(id);
        db.update("INSERT INTO toss_test_customer(member_id, customer_key) VALUES (?,?) "
                + "ON DUPLICATE KEY UPDATE member_id=member_id", id, UUID.randomUUID().toString());
        String request = UUID.randomUUID().toString();
        db.update("INSERT INTO toss_test_registration(request_id,member_id,expires_at) VALUES (?,?,?)",
                request, id, now().plusMinutes(10));
        return Map.of("customerKey", customer(id), "requestId", request);
    }

    public Long finish(Long id, String request, String customerKey, String auth) {
        if (auth == null || auth.isBlank() || auth.length() > 2048) throw new ResponseStatusException(BAD_REQUEST);
        // 발급 결과가 불분명해도 같은 인증 키로 재발급하지 않도록 먼저 소비한다.
        try {
            consumeRegistration(id, request, customerKey, auth);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw new ResponseStatusException(CONFLICT);
        }
        JsonNode result = toss.issue(id, customerKey, auth);
        return saveIssuedCard(id, customerKey, result);
    }

    private void consumeRegistration(Long id, String request, String customerKey, String auth) {
        tx.executeWithoutResult(status -> {
            lock(id);
            if (!Objects.equals(customerKey, customer(id)) ||
                    db.update("UPDATE toss_test_registration SET auth_hash=SHA2(?,256) WHERE request_id=? "
                            + "AND member_id=? AND expires_at>? AND auth_hash IS NULL",
                            auth, request, id, now()) != 1) throw new ResponseStatusException(CONFLICT);
        });
    }

    private Long saveIssuedCard(Long id, String customerKey, JsonNode result) {
        String billing = result.path("billingKey").asText("");
        String number = result.path("card").path("number").asText("").replace("-", "");
        String issuer = result.path("card").path("issuerCode").asText("");
        if (!customerKey.equals(result.path("customerKey").asText()) || billing.isBlank()
                || !"카드".equals(result.path("method").asText())
                || !issuer.matches("[A-Z0-9]{2}") || !number.matches("[0-9*Xx]{6,20}")) {
            throw new ResponseStatusException(BAD_GATEWAY);
        }
        return tx.execute(status -> {
            Member member = lock(id);
            List<Card> list = active(id);
            boolean first = list.stream().noneMatch(TossGateway::isTestCard);
            if (first) clearDefault(list);
            Card saved = cards.saveAndFlush(Card.builder().member(member).isDefault(first)
                    .cardName(issuerName(issuer)).last(number.substring(number.length() - 4))
                    .billingKeyEncrypted(toss.protect(id, billing, true)).status("ACTIVE").build());
            return saved.getCardId();
        });
    }

    private String issuerName(String code) {
        switch (code) {
            case "3K": return "기업 BC";
            case "46": return "광주은행";
            case "30": return "산업은행";
            case "38": return "새마을금고";
            case "62": return "신협";
            case "36": return "씨티카드";
            case "37": return "우체국";
            case "39": return "저축은행";
            case "35": return "전북은행";
            case "42": return "제주은행";
            case "3A": return "케이뱅크";
            case "34": return "수협은행";
            case "11": return "KB국민카드";
            case "21": return "하나카드";
            case "31": return "BC카드";
            case "41": return "신한카드";
            case "51": return "삼성카드";
            case "61": return "현대카드";
            case "71": return "롯데카드";
            case "91": return "NH농협카드";
            case "33": case "W1": return "우리카드";
            case "15": return "카카오뱅크";
            case "24": return "토스뱅크";
            default: return "카드사 " + code;
        }
    }

    private List<Card> active(Long id) {
        return cards.findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(id, "ACTIVE");
    }

    Card owned(Long id, Long cardId) {
        return active(id).stream().filter(TossGateway::isTestCard)
                .filter(c -> c.getCardId().equals(cardId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private void clearDefault(List<Card> list) {
        list.forEach(c -> c.setIsDefault(false));
        cards.flush();
    }

    @Transactional
    public void manage(Long id, Long cardId, boolean remove) {
        lock(id);
        List<Card> list = active(id);
        Card card = owned(id, cardId);
        if (!history.findByMember_MemberIdAndPayTypeAndStatus(id, "TOSS_TEST", "PENDING").isEmpty())
            throw new ResponseStatusException(CONFLICT, "결제 결과를 먼저 확인해 주세요.");
        for (MembershipUser item : subscriptions.findByMember_MemberIdOrderByMembershipUserIdDesc(id)) {
            if (!Boolean.TRUE.equals(item.getAutoPayment()) || item.getCancelAt() != null
                    || !"SUCCESS".equals(item.getStatus()) || !TossGateway.isTestCard(item.getCard())) continue;
            if (item.getNextPayAt() == null || item.getEndAt() == null
                    || item.getEndAt().toLocalDate().isBefore(now().toLocalDate())) continue;
            if (remove && cardId.equals(item.getCard().getCardId())) throw new ResponseStatusException(CONFLICT);
            if (!remove && item.getNextPayAt().isAfter(now())) item.setCard(card);
        }
        if (!remove) {
            clearDefault(list);
            card.setIsDefault(true);
        } else {
            boolean wasDefault = Boolean.TRUE.equals(card.getIsDefault());
            card.setDeletedAt(now());
            card.setIsDefault(false);
            card.setBillingKeyEncrypted("toss-test:v1:REVOKED");
            cards.flush();
            if (wasDefault) list.stream().filter(c -> c.getDeletedAt() == null && TossGateway.isTestCard(c)).findFirst()
                    .ifPresent(c -> c.setIsDefault(true));
        }
    }
}
