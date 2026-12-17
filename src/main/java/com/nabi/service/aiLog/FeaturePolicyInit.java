package com.nabi.service.aiLog;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.nabi.entity.FeaturePolicy;
import com.nabi.repository.FeaturePolicyRepository;

/**
 * AI 기능 코드 자동 등록
 * - ai_call_log.ai_fn_id가 feature_policy를 가리키는 FK라서, 코드가 없으면 AI 기록 저장이 실패함
 * - 서버가 켜질 때 한 번 돌면서 아래 목록 중 DB에 없는 코드만 넣음
 * - 이미 있는 코드는 안 건드림 → 관리자가 바꾼 이름 · 한도는 그대로 유지
 * - AI 기능을 새로 만들면 FEATURES에 한 줄만 추가하면 됨
 */
@Component
public class FeaturePolicyInit implements org.springframework.boot.CommandLineRunner {

	@Autowired
	private FeaturePolicyRepository featurePolicyRepository;

	// 기능 코드 → 이름 (aiLogService.post에 넘기는 코드와 같아야 함)
	private static final Map<String, String> FEATURES = new LinkedHashMap<>();
	static {
		FEATURES.put("CONSULT_CHAT", "입시 상담 채팅");
		FEATURES.put("CONSULT_SUMMARY", "입시 상담 요약");
		FEATURES.put("CONSULT_REPORT", "입시 상담 첫 답변");
		FEATURES.put("ROADMAP", "입시 로드맵 생성");
		FEATURES.put("JOKBO_RECOGNIZE", "족보 문항 인식");
		FEATURES.put("JOKBO_ANALYZE", "족보 경향 분석");
		FEATURES.put("JOKBO_GROUP", "족보 단원 · 유형 이름 정리");
		FEATURES.put("RECORD_PARSE", "학생부 인식");
		FEATURES.put("SCORE_PARSE", "성적표 인식");
	}

	// Spring이 다 켜진 직후 한 번 실행됨
	@Override
	public void run(String... args) {
		int added = 0;
		for(Map.Entry<String, String> f : FEATURES.entrySet()) {
			try {
				if(featurePolicyRepository.existsById(f.getKey())) continue; // 이미 있으면 그대로
				featurePolicyRepository.save(FeaturePolicy.builder()
						.featureCode(f.getKey())
						.name(f.getValue())
						.build()); // 켜짐 여부 3개는 @PrePersist가 true로 채움
				added++;
			} catch(Exception e) {
				// 하나 실패해도 서버는 계속 켜지게
				e.printStackTrace();
				System.out.println("[기능 코드] 등록 실패 - " + f.getKey());
			}
		}
		System.out.println("[기능 코드] 확인 - 새로 등록 " + added + "개");
	}
}