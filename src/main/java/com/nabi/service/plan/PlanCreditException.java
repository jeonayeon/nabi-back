package com.nabi.service.plan;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 크레딧이 모자라서 플래너 기능을 막을 때 던진다.
 * 응답은 402. 화면이 409(이미 진행 중인 플랜 등)와 구분해서 안내한다.
 */
public class PlanCreditException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/** 막힌 요청의 응답 error 값 */
	public static final String SHORT = "CREDIT_SHORT";

	private final int required;
	private final int remaining;

	public PlanCreditException(int required, int remaining) {
		super("크레딧이 부족해요. 필요 " + required + " · 보유 " + remaining);
		this.required = required;
		this.remaining = remaining;
	}

	public Map<String, Object> toBody() {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("error", SHORT);
		body.put("message", getMessage());
		body.put("required", required);
		body.put("remaining", remaining);
		body.put("shortfall", Math.max(0, required - remaining));
		return body;
	}

	public ResponseEntity<Map<String, Object>> toResponse() {
		return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(toBody());
	}
}
