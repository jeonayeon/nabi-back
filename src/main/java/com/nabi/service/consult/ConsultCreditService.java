package com.nabi.service.consult;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.entity.CreditBalance;
import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.service.credit.CreditService;
import com.nabi.service.credit.CreditUsageService;

/**
 * [입시 크레딧] 추가: 입시 상담 AI 크레딧 차감
 * - 상담 시작(첫 답변) · 대화 · 요약(상담 끝내기) · 로드맵 만들기 4곳
 * - 금액은 feature_policy 표의 credit_cost (실제 AI 비용 평균으로 잡은 고정값, 관리자가 바꿀 수 있음)
 * - 순서: AI 부르기 전에 선차감(reserve) → 성공하면 확정(complete) / 실패하면 돌려줌(refund)
 * - 대화는 표가 나오면 검색까지 해서 훨씬 비쌈 → [대화 기본+추가] 기본 금액 + 표 추가 금액을 따로 선차감하고,
 *   답에 표가 없으면 표 추가 금액만 돌려줌 (팀 채점 크레딧의 기본 + 문제당 구조와 같음)
 * - reserve · complete · refund는 각자 새 트랜잭션(REQUIRES_NEW)이라 상담 저장이 롤백돼도 크레딧 기록은 따로 남음
 */
@Service
public class ConsultCreditService {

	// [상담 시작 코드] 수정: AI_CONSULT_START → 원래 있던 AI_ADMISSION (AI 입시 컨설팅) - 기록 · 차감을 같은 코드로
	public static final String START = "AI_ADMISSION";                // 상담 시작 (첫 답변)
	public static final String CHAT = "AI_CONSULT_CHAT";              // 대화 기본 - 질문마다 늘 냄
	public static final String CHAT_TABLE = "AI_CONSULT_CHAT_TABLE";  // [대화 기본+추가] 수정: 표 추가분 - 표가 나왔을 때만 (검색 비용)
	public static final String SUMMARY = "AI_CONSULT_SUMMARY";        // 상담 끝내기 (요약)
	public static final String ROADMAP = "AI_CONSULT_ROADMAP";        // 로드맵 만들기

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	@Autowired
	private CreditUsageService creditUsageService;
	@Autowired
	private CreditService creditService;
	@Autowired
	private FeaturePolicyRepository featurePolicyRepository;

	// 크레딧이 모자라거나 쓸 수 없을 때 - 크레딧 서비스가 정한 상태 번호 · 문구 그대로 들고 감
	//   (팀 크레딧 기능과 같게: 부족 409 · 이용권 불가 403 등, 컨트롤러가 {status, error, message}로 돌려줌)
	public static class CreditException extends Exception {
		private final HttpStatus status;
		public CreditException(HttpStatus status, String message) { super(message); this.status = status; }
		public HttpStatus getStatus() { return status; }
	}

	// 선차감 - 식별키는 다른 크레딧 기능처럼 "기능:대상 번호" + 시각
	//   ref: 상담 번호 · 턴 번호처럼 어느 요청인지 (예: "17", "17:3")
	//   끝에 시각(ms)을 붙이는 이유: 실패해서 돌려준 뒤 같은 상담 · 턴을 다시 눌러도 키가 겹치지 않게 (같은 키는 "이미 처리됨"으로 막힘)
	public String reserve(Long memberId, String code, String ref) throws CreditException {
		String key = code.replace("AI_", "") + ":" + ref + ":" + System.currentTimeMillis();
		try {
			creditUsageService.reserve(memberId, code, 1, key);
		} catch(ResponseStatusException e) {
			// 예: 409 "AI 크레딧이 부족합니다. 남은 크레딧: 3C, 필요한 크레딧: 65C"
			throw new CreditException(e.getStatus(),
					e.getReason() == null ? "AI 크레딧을 확인하지 못했습니다." : e.getReason());
		}
		return key;
	}

	// 컨트롤러 응답 - 팀 예외 처리(ProblemUploadExceptionHandler)와 같은 모양 {status, error, message}
	public static Map<String, Object> errorBody(CreditException e) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", e.getStatus().value());
		HttpStatus hs = e.getStatus();
		m.put("error", hs == null ? "" : hs.getReasonPhrase());
		m.put("message", e.getMessage());
		return m;
	}

	// 확정 - AI 답이 정상으로 왔을 때
	public void complete(Long memberId, String key) {
		try {
			creditUsageService.complete(memberId, key);
		} catch(Exception e) {
			// 이미 차감은 됐고 확정 표시만 실패한 것 - 상담은 그대로 진행
			e.printStackTrace();
			System.out.println("[입시 크레딧] 확정 실패 - " + key);
		}
	}

	// 돌려주기 - AI 실패 · 저장 실패 때 (key가 null이면 차감 전에 실패한 것)
	public void refund(Long memberId, String key) {
		if(key == null) return;
		try {
			creditUsageService.refund(memberId, key);
		} catch(Exception e) {
			e.printStackTrace();
			System.out.println("[입시 크레딧] 환불 실패 - " + key);
		}
	}

	// [대화 기본+추가] 수정: 예전엔 표 있는 금액(700)을 잡았다가 표가 없으면 다 돌려주고 기본(90)을 다시 잡았음
	//   → 기본 + 표 추가분을 따로 잡고, 표가 없으면 추가분만 돌려줌
	// 대화 선차감 - [기본 키, 표 추가 키]
	//   추가분 잡다가 모자라면 먼저 잡은 기본도 돌려주고 "크레딧 부족" 그대로 올려보냄
	public String[] reserveChat(Long memberId, String ref) throws CreditException {
		String baseKey = reserve(memberId, CHAT, ref);
		try {
			String extraKey = reserve(memberId, CHAT_TABLE, ref);
			return new String[] { baseKey, extraKey };
		} catch(CreditException e) {
			refund(memberId, baseKey);
			throw e;
		}
	}

	// 대화 정산 - 기본은 확정, 표 추가분은 표가 있으면 확정 · 없으면 돌려줌
	public void settleChat(Long memberId, String[] keys, boolean hasTable) {
		complete(memberId, keys[0]);
		if(hasTable) complete(memberId, keys[1]);
		else refund(memberId, keys[1]);
	}

	// 대화 실패 - 둘 다 돌려줌
	public void refundChat(Long memberId, String[] keys) {
		if(keys == null) return;
		refund(memberId, keys[0]);
		refund(memberId, keys[1]);
	}

	// 화면 안내용 - 기능별 금액 + 남은 크레딧
	@Transactional
	public Map<String, Object> policy(Long memberId) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("start", cost(START));
		m.put("chat", cost(CHAT));
		// [대화 기본+추가] 화면에는 "표가 나오면 낼 전체 금액" = 기본 + 표 추가분 (화면 문구는 그대로)
		Integer chat = cost(CHAT), extra = cost(CHAT_TABLE);
		m.put("chatTable", chat == null || extra == null ? null : chat + extra);
		m.put("summary", cost(SUMMARY));
		m.put("roadmap", cost(ROADMAP));
		CreditBalance credit = creditService.ensureCurrentCredit(memberId,
				LocalDateTime.now(KST).truncatedTo(ChronoUnit.MICROS));
		m.put("remaining", credit.getBalance());
		return m;
	}

	// 정책 금액 - 없으면 null (화면은 금액 안내를 빼고 보여 줌)
	private Integer cost(String code) {
		return featurePolicyRepository.findById(code).map(p -> p.getCreditCost()).orElse(null);
	}
}
