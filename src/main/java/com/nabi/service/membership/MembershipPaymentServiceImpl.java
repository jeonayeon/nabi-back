package com.nabi.service.membership;

import com.fasterxml.jackson.databind.JsonNode;
import com.nabi.dto.membership.MembershipPaymentRequestDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;
import com.nabi.entity.*;
import com.nabi.repository.*;
import com.nabi.service.credit.CreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import javax.persistence.EntityManager;
import java.time.*;
import java.util.*;

import static com.nabi.service.membership.BillingCards.now;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class MembershipPaymentServiceImpl implements MembershipPaymentService {
    static final String TEST = "TOSS_TEST";
    private final MembershipRepository plans;
    private final MembershipUserRepository users;
    private final MembershipHistoryRepository history;
    private final CreditService credits;
    private final CreditBalanceRepository balances;
    private final CreditHistoryRepository creditHistory;
    private final BillingCards cards;
    private final TossGateway toss;
    private final TransactionTemplate tx;
    private final PaymentQueryServiceImpl query;
    private final EntityManager entityManager;

    @Override
    public PaymentHistoryResponseDto purchase(Long id, MembershipPaymentRequestDto request) {
        if (request == null || request.getCardId() == null || request.getMembershipId() == null
                || !Boolean.TRUE.equals(request.getPaymentAgreed()) || !Boolean.TRUE.equals(request.getTermsAgreed())
                || request.getIdempotencyKey() == null || !request.getIdempotencyKey().matches(
                        "[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}"))
            throw new ResponseStatusException(BAD_REQUEST);
        return submit(id, request, null);
    }

    // 외부 요청 경로와 스케줄러가 없는 승인 후 수동 검증용 진입점
    @Override
    public PaymentHistoryResponseDto renew(Long id, Long subscriptionId) {
        return submit(id, null, Objects.requireNonNull(subscriptionId));
    }

    private boolean paid(MembershipUser item) {
        return "SUCCESS".equals(item.getStatus()) && "PREMIUM".equals(item.getMembership().getType())
                && item.getStartAt() != null && item.getEndAt() != null
                && item.getEndAt().isAfter(item.getStartAt());
    }

    private void checkRenewal(MembershipUser current, Long subscriptionId, LocalDateTime time) {
        if (current == null || !current.getMembershipUserId().equals(subscriptionId)
                || !Boolean.TRUE.equals(current.getAutoPayment()) || current.getCancelAt() != null
                || !TossGateway.isTestCard(current.getCard()) || current.getNextPayAt() == null
                || !current.getNextPayAt().equals(current.getEndAt())
                || current.getNextPayAt().isAfter(time)
                || !current.getEndAt().toLocalDate().equals(time.toLocalDate()))
            throw new ResponseStatusException(CONFLICT);
    }

    // 주문을 먼저 커밋한다. 외부 통신 중에는 회원 잠금을 보유하지 않는다.
    private PaymentHistoryResponseDto submit(Long id, MembershipPaymentRequestDto request, Long renewal) {
        boolean purchase = renewal == null;
        String order = "NABI-" + UUID.randomUUID();
        Map<String, String> credentials = new HashMap<>();
        Long historyId = tx.execute(status -> {
            Member member = cards.lock(id);
            LocalDateTime time = now();
            List<MembershipUser> previous = users.findByMember_MemberIdOrderByMembershipUserIdDesc(id);
            MembershipUser current = previous.stream().filter(this::paid).findFirst().orElse(null);
            if (!purchase) checkRenewal(current, renewal, time);
            String key = purchase ? request.getIdempotencyKey() : "renew-" + renewal;
            MembershipHistory existing = history.findByIdempotencyKey(key).orElse(null);
            if (existing != null) {
                if (!TEST.equals(existing.getPayType()) || !existing.getMember().getMemberId().equals(id)
                        || (purchase && (!existing.getMembership().getMembershipId().equals(request.getMembershipId())
                        || !existing.getCard().getCardId().equals(request.getCardId())
                        || !existing.getAmount().equals(request.getAmount()))))
                    throw new ResponseStatusException(CONFLICT);
                return existing.getHistoryId();
            }
            if (previous.stream().anyMatch(u -> paid(u) && u.getEndAt().isAfter(time))
                    || !history.findByMember_MemberIdAndPayTypeAndStatus(id, TEST, "PENDING").isEmpty())
                throw new ResponseStatusException(CONFLICT);
            Membership product = purchase ? plans.findById(request.getMembershipId())
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND))
                    : current.getNextMembership() != null ? current.getNextMembership() : current.getMembership();
            PremiumPlan.validate(product, plans);
            if (purchase && !product.getPrice().equals(request.getAmount()))
                throw new ResponseStatusException(CONFLICT, "요금제 금액을 확인해 주세요.");
            Card card = cards.owned(id, purchase ? request.getCardId() : current.getCard().getCardId());
            credentials.put("customer", cards.customer(id));
            credentials.put("billing", toss.protect(id, card.getBillingKeyEncrypted(), false));
            credentials.put("amount", product.getPrice().toString());
            credentials.put("name", "나비 프리미엄 " + product.getDurationMonths() + "개월");
            LocalDateTime start = purchase ? time : current.getEndAt();
            return history.saveAndFlush(MembershipHistory.builder().member(member).membership(product)
                    .card(card).orderNo(order).type(purchase ? "PURCHASE" : "RENEWAL")
                    .payType(TEST).status("PENDING").amount(product.getPrice()).idempotencyKey(key)
                    .periodStart(start).periodEnd(start.plusMonths(product.getDurationMonths())).build())
                    .getHistoryId();
        });
        if (credentials.isEmpty()) return query.getPaymentDetail(id, historyId);
        JsonNode result;
        try {
            result = toss.charge(id, credentials.get("billing"), credentials.get("customer"), order,
                    Integer.parseInt(credentials.get("amount")), credentials.get("name"));
        } catch (TossGateway.Declined rejected) {
            return settle(id, historyId, null);
        } catch (ResponseStatusException uncertain) {
            return reconcile(id, historyId);
        } finally {
            credentials.clear();
        }
        return settle(id, historyId, result);
    }

    private MembershipHistory owned(Long id, Long historyId) {
        return history.findByHistoryIdAndMember_MemberId(historyId, id)
                .filter(h -> TEST.equals(h.getPayType()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    @Override
    public PaymentHistoryResponseDto reconcile(Long id, Long historyId) {
        toss.require(id);
        PaymentHistoryResponseDto saved = query.getPaymentDetail(id, historyId);
        if (!TEST.equals(saved.getPayType()) || !"PENDING".equals(saved.getStatus())) return saved;
        if ("REFUND".equals(saved.getType())) {
            Long original = tx.execute(status -> Long.valueOf(
                    owned(id, historyId).getIdempotencyKey().substring("refund-".length())));
            return cancel(id, original);
        }
        JsonNode result;
        try {
            result = toss.lookup(id, saved.getOrderNo());
        } catch (TossGateway.Declined | ResponseStatusException uncertain) {
            return saved;
        }
        return settle(id, historyId, result);
    }

    static boolean matches(MembershipHistory h, JsonNode result) {
        JsonNode amount = result.path("totalAmount");
        return h.getOrderNo().equals(result.path("orderId").asText())
                && amount.isIntegralNumber() && amount.canConvertToInt() && amount.intValue() == h.getAmount()
                && "KRW".equals(result.path("currency").asText())
                && result.path("paymentKey").isTextual() && !result.path("paymentKey").asText().isBlank()
                && result.path("paymentKey").asText().length() <= 200;
    }

    private PaymentHistoryResponseDto settle(Long id, Long historyId, JsonNode result) {
        return tx.execute(status -> {
            // 같은 HTTP 요청의 영속성 컨텍스트에 남은 결제 대기 상태를 재사용하지 않는다.
            entityManager.clear();
            Member member = cards.lock(id);
            MembershipHistory h = owned(id, historyId);
            if (!"PENDING".equals(h.getStatus())) return query.toPaymentHistoryDto(h);
            String state = result == null ? "ABORTED" : result.path("status").asText();
            if (result != null && !matches(h, result)) return query.toPaymentHistoryDto(h);
            if ("ABORTED".equals(state) || "EXPIRED".equals(state)) {
                h.setStatus("FAILED");
                h.setFailureCode(state);
            } else if ("DONE".equals(state) && "카드".equals(result.path("method").asText())
                    && result.path("balanceAmount").asLong(-1) == h.getAmount()) {
                LocalDateTime paidAt = OffsetDateTime.parse(result.path("approvedAt").asText())
                        .atZoneSameInstant(ZoneId.of("Asia/Seoul")).toLocalDateTime();
                Membership product = h.getMembership();
                if (!h.getPeriodStart().plusMonths(product.getDurationMonths()).equals(h.getPeriodEnd()))
                    return query.toPaymentHistoryDto(h);
                LocalDateTime start = "RENEWAL".equals(h.getType()) ? h.getPeriodStart() : paidAt;
                // 무료 지급 건과 시작 시각이 정확히 겹치면 해당 잔액을 덮어쓰지 않는다.
                if (balances.findByMember_MemberIdAndPeriodStart(id, start).isPresent()) {
                    start = start.plusSeconds(1);
                    if (balances.findByMember_MemberIdAndPeriodStart(id, start).isPresent())
                        return query.toPaymentHistoryDto(h);
                }
                LocalDateTime activation = start;
                LocalDateTime end = start.plusMonths(product.getDurationMonths());
                List<MembershipUser> previous = users.findByMember_MemberIdOrderByMembershipUserIdDesc(id);
                if (previous.stream().anyMatch(u -> paid(u) && u.getEndAt().isAfter(activation)))
                    return query.toPaymentHistoryDto(h);
                MembershipUser subscription = users.save(MembershipUser.builder().member(member).membership(product)
                        .card(h.getCard()).startAt(start).endAt(end).nextPayAt(end)
                        .autoPayment(true).autoPoint(false).status("SUCCESS").build());
                h.setMembershipUser(subscription);
                h.setPgTid(result.path("paymentKey").asText());
                h.setPaidAt(paidAt);
                h.setPeriodStart(start);
                h.setPeriodEnd(end);
                h.setStatus("SUCCESS");
                history.flush();
                LocalDateTime timestamp = now();
                credits.ensureCurrentCredit(id, timestamp.isBefore(start) ? start : timestamp);
            }
            return query.toPaymentHistoryDto(h);
        });
    }

    // 구독 해지와 별도로, 원 결제마다 취소 요청을 한 건만 보존한다.
    @Override
    public PaymentHistoryResponseDto cancel(Long id, Long historyId) {
        String key = "refund-" + historyId;
        boolean[] created = {false};
        MembershipHistory original = tx.execute(status -> {
            cards.lock(id);
            MembershipHistory order = owned(id, historyId);
            if ("REFUND".equals(order.getType()) || order.getPgTid() == null)
                throw new ResponseStatusException(CONFLICT);
            MembershipHistory previous = history.findByIdempotencyKey(key).orElse(null);
            if (previous != null) {
                if ("FAILED".equals(previous.getStatus())) throw new ResponseStatusException(CONFLICT);
                return order;
            }
            checkUnused(id, order);
            history.saveAndFlush(MembershipHistory.builder().member(order.getMember())
                    .membershipUser(order.getMembershipUser()).membership(order.getMembership())
                    .card(order.getCard()).type("REFUND").payType(TEST).status("PENDING")
                    .amount(order.getAmount()).orderNo("CANCEL-" + order.getOrderNo())
                    .idempotencyKey(key).periodStart(order.getPeriodStart()).periodEnd(order.getPeriodEnd()).build());
            created[0] = true;
            return order;
        });
        if ("CANCELED".equals(original.getStatus())) return query.getPaymentDetail(id, historyId);
        // 이전 취소가 불확실하면 주문 조회만 수행한다. 취소 요청을 다시 전송하지 않는다.
        JsonNode response;
        if (created[0]) {
            try {
                response = toss.cancel(id, original.getPgTid(), original.getOrderNo());
            } catch (TossGateway.Declined rejected) {
                // 명시적 거절 시에는 취소 요청만 실패 처리하고 이용권·잔액은 유지한다.
                tx.executeWithoutResult(status -> {
                    entityManager.clear();
                    cards.lock(id);
                    MembershipHistory refund = history.findByIdempotencyKey(key).orElseThrow();
                    if ("PENDING".equals(refund.getStatus())) {
                        refund.setFailureCode("REFUND_REJECTED");
                        refund.setStatus("FAILED");
                    }
                });
                throw rejected;
            }
        } else {
            response = toss.lookup(id, original.getOrderNo());
        }
        if (!matches(original, response) || !original.getPgTid().equals(response.path("paymentKey").asText())
                || !"CANCELED".equals(response.path("status").asText())
                || !response.path("balanceAmount").isIntegralNumber()
                || response.path("balanceAmount").asLong(-1) != 0 || !fullRefund(original, response))
            throw new ResponseStatusException(BAD_GATEWAY, "취소 결과 확인이 필요합니다.");
        return tx.execute(status -> {
            entityManager.clear();
            cards.lock(id);
            MembershipHistory order = owned(id, historyId);
            MembershipHistory refund = history.findByIdempotencyKey(key).orElseThrow();
            if ("SUCCESS".equals(refund.getStatus())) return query.toPaymentHistoryDto(order);
            LocalDateTime time = now();
            MembershipUser subscription = order.getMembershipUser();
            subscription.setStatus("CANCEL");
            subscription.setCancelAt(time);
            subscription.setAutoPayment(false);
            subscription.setAutoPoint(false);
            subscription.setNextPayAt(null);
            subscription.setNextMembership(null);
            order.setStatus("CANCELED");
            refund.setStatus("SUCCESS");
            refund.setPaidAt(time);
            history.flush();
            restoreCredits(id, order, time);
            return query.toPaymentHistoryDto(order);
        });
    }

    private boolean fullRefund(MembershipHistory order, JsonNode result) {
        JsonNode cancels = result.path("cancels");
        return cancels.isArray() && cancels.size() == 1
                && cancels.get(0).path("cancelAmount").isIntegralNumber()
                && cancels.get(0).path("cancelAmount").asLong(-1) == order.getAmount()
                && "DONE".equals(cancels.get(0).path("cancelStatus").asText());
    }

    private void checkUnused(Long id, MembershipHistory order) {
        MembershipUser current = order.getMembershipUser();
        LocalDateTime time = now();
        if (!"SUCCESS".equals(order.getStatus()) || current == null || !paid(current)
                || !id.equals(current.getMember().getMemberId())
                || !current.getStartAt().equals(order.getPeriodStart()) || time.isBefore(current.getStartAt())
                || !time.isBefore(current.getStartAt().plusMonths(1)) || !time.isBefore(current.getEndAt()))
            throw new ResponseStatusException(CONFLICT);
        CreditBalance first = balances.findByMember_MemberIdAndPeriodStart(id, current.getStartAt())
                .orElseThrow(() -> new ResponseStatusException(CONFLICT));
        if (!first.getBalance().equals(first.getGranted()) || !time.isBefore(first.getPeriodEnd())
                || creditHistory.existsByCreditBalance_CreditBalanceIdAndType(first.getCreditBalanceId(), "USE"))
            throw new ResponseStatusException(CONFLICT, "사용 이력이 있는 이용권은 취소할 수 없습니다.");
    }

    private void restoreCredits(Long id, MembershipHistory order, LocalDateTime time) {
        LocalDateTime start = order.getPeriodStart();

        for (CreditBalance balance : balances.findByMember_MemberIdOrderByPeriodStartDesc(id)) {

            // 최초 지급된 무료 크레딧 지갑은 유지
            if (Boolean.TRUE.equals(balance.getFreeWallet())) {
                continue;
            }

            // 취소된 프리미엄 이용권의 크레딧 사용 기간 종료
            if (!balance.getPeriodStart().isBefore(start)
                    && balance.getPeriodStart().isBefore(order.getPeriodEnd())) {

                if (balance.getPeriodEnd().isAfter(time)) {
                    balance.setPeriodEnd(time);
                }
            }
        }

        balances.flush();

        // 기존 무료 크레딧 지갑으로 복귀
        credits.ensureCurrentCredit(id, time);
    }
}
