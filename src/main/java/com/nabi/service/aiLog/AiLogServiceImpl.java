package com.nabi.service.aiLog;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import com.nabi.entity.AiCallLog;
import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.Member;
import com.nabi.repository.AiCallLogRepository;
import com.nabi.repository.FeaturePolicyRepository;

@Service
public class AiLogServiceImpl implements AiLogService {
	/**
	 * LLM 호출 기록 (ai_call_log)
	 * - 파이썬이 응답 헤더(X-AI-Model · Input · Output · Cost · Ms)로 사용량을 보내 줌 → 꺼내서 저장
	 * - 헤더 없는 성공(LLM 안 쓴 요청)은 기록 안 함
	 */
	
	@Autowired
	private AiCallLogRepository aiCallLogRepository;
	// 달러 → 원 환율
	private static final BigDecimal KRW_RATE = new BigDecimal("1450");
	@Autowired
	private FeaturePolicyRepository featurePolicyRepository;	
	
	
	// REQUIRES_NEW: 부른 쪽(로드맵 만들기 등)과 따로 트랜잭션 → 그쪽이 실패해서 롤백돼도 기록은 남음
	// noRollbackFor: 파이썬 실패로 예외를 던져도 방금 저장한 ERROR 기록은 지우지 않음	
	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = Exception.class)
	public Map<String, Object> post(Long memberId, String featureCode, String url, Object body) throws Exception {
		long start = System.currentTimeMillis();
		try {
			ResponseEntity<Map> res = new RestTemplate().postForEntity(url,  body, Map.class);
			Map<String, Object> result = res.getBody();
			
			// 파이썬이 {"error": "..."}로 실패를 알려 준 경우도 ERROR (HTTP는 200이라도)
			String pyError = (result != null && result.get("error") != null)
					? String.valueOf(result.get("error")) : null;
			save(memberId, featureCode, res.getHeaders(), start,
					pyError == null ? "SUCCESS" : "ERROR",
					pyError == null ? null : "PY_ERROR", pyError);
			return result;
		} catch(HttpStatusCodeException e) {
			// 파이썬이 4xx · 5xx
			save(memberId, featureCode, e.getResponseHeaders(), start, "ERROR",
					"HTTP_" + e.getRawStatusCode(), e.getResponseBodyAsString());
			throw e;
		} catch(Exception e) {
			save(memberId, featureCode, null, start, "ERROR", e.getClass().getSimpleName(), e.getMessage());
			throw e;
		}
	}
	
	// 기록 한 줄 저장 - 저장이 실패해도(기능 코드 없음 등) 기능은 계속되게 예외 안 넘김
	private void save(Long memberId, String featureCode, HttpHeaders h, long start,
			String status, String errorType, String errorMessage) {
		
		String model = h == null ? null : h.getFirst("X-AI-Model");
		if(model == null && "SUCCESS".equals(status)) return; // LLM 안 쓴 성공 요청
		
		// 기능 코드가 feature_policy에 없으면 기록만 건너뜀
		// (저장을 시도하다 실패하면 트랜잭션이 롤백 표시돼서 본 기능까지 실패하기 때문)
		if(!featurePolicyRepository.existsById(featureCode)) {
			System.out.println("[AI 기록 건너뜀] feature_policy에 없는 코드 - " + featureCode);
			return;
		}		
		
		try {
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
					.durationMs((int) (System.currentTimeMillis() - start))
					.finishedAt(LocalDateTime.now())
					.errorType(errorType)
					.errorMessage(errorMessage == null ? null
							: (errorMessage.length() > 2000 ? errorMessage.substring(0, 2000) : errorMessage))
					.build();
			aiCallLogRepository.save(log);
		} catch(Exception e) {
			e.printStackTrace();
			System.out.println("[AI 기록 실패] " + featureCode + " - " + e.getMessage());
		}
	}
	
	// 헤더 숫자 → Integer (없으면 null)
	private Integer toInt(HttpHeaders h, String name) {
		if(h == null || h.getFirst(name) == null) return null;
		return Integer.valueOf(h.getFirst(name));
	}
}