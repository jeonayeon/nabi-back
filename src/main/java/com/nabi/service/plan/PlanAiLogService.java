package com.nabi.service.plan;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.AiCallLog;
import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.Member;
import com.nabi.repository.AiCallLogRepository;

/**
 * 플래너 AI 호출 기록 (ai_call_log)
 * - 저장하는 값은 팀원의 AiLogServiceImpl과 같게 맞춤 (원화 환산, provider, status)
 * - 다른 점: 파이썬 호출은 PythonClient가 하고, 여기서는 응답을 받은 뒤 저장만 함.
 *   AI를 기다리는 동안 트랜잭션(DB 연결)을 잡고 있지 않음. studyNote처럼 동시에 여러 번 부르는 곳이 있어서
 */
@Service
public class PlanAiLogService {

	private static final BigDecimal KRW_RATE = new BigDecimal("1450"); // AiLogServiceImpl과 같은 환율

	@Autowired
	private AiCallLogRepository aiCallLogRepository;

	// REQUIRES_NEW: 부른 쪽이 롤백해도(수정하기 미리 보기 등) 기록은 남음
	// 저장 실패(feature_policy에 코드 없음 등)는 커밋 때 예외로 나오므로 PythonClient가 잡아서 기능은 계속됨
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void save(Long memberId, String featureCode, HttpHeaders h, long durationMs,
			String status, String errorType, String errorMessage) {

		String model = h == null ? null : h.getFirst("X-AI-Model");
		if (model == null && "SUCCESS".equals(status)) return; // AI를 안 부른 성공 요청

		// 파이썬이 중간에 실패한 호출을 알려 주면 메시지에 덧붙임 (다시 시도해서 성공했으면 status는 그대로)
		String aiError = h == null || h.getFirst("X-AI-Error") == null ? null
				: URLDecoder.decode(h.getFirst("X-AI-Error"), StandardCharsets.UTF_8);
		if (aiError != null && !"SUCCESS".equals(status)) {
			errorMessage = errorMessage == null ? aiError : errorMessage + " / " + aiError;
		}

		AiCallLog log = AiCallLog.builder()
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.aiFn(FeaturePolicy.builder().featureCode(featureCode).build())
				.requestId(UUID.randomUUID().toString())
				.provider("ANTHROPIC")
				.modelName(model == null ? "unknown" : model)
				.inputTokens(toInt(h, "X-AI-Input"))
				.outputTokens(toInt(h, "X-AI-Output"))
				.cost(h == null || h.getFirst("X-AI-Cost") == null ? null
						: new BigDecimal(h.getFirst("X-AI-Cost")).multiply(KRW_RATE))
				.currency("KRW")
				.status(status)
				.durationMs((int) durationMs)
				.finishedAt(LocalDateTime.now())
				.errorType(errorType)
				.errorMessage(errorMessage == null ? null
						: (errorMessage.length() > 2000 ? errorMessage.substring(0, 2000) : errorMessage))
				.build();
		aiCallLogRepository.save(log);
	}

	private Integer toInt(HttpHeaders h, String name) {
		if (h == null || h.getFirst(name) == null) return null;
		try {
			return Integer.valueOf(h.getFirst(name));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
