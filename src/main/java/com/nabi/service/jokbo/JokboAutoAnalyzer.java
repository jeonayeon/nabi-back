package com.nabi.service.jokbo;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class JokboAutoAnalyzer {
	/**
	 * 족보 경향 자동 분석
	 * - 관리자가 족보를 승인하면 그 자리에서 바로 분석됨 → 새로고침 안 눌러도 됨
	 * - 서비스와 다른 클래스라서 analyzeJokbo가 따로 트랜잭션으로 돎
	 */
	
	@Autowired
	private JokboService jokboService;
	
	// [자동 분석 정리] 삭제: 10분마다 돌던 스케줄러(run) 제거 - 승인 즉시 분석(onApproved)만 남김
	
	// 관리자가 승인하면 바로 분석 - 승인 메서드가 보낸 JokboApprovedEvent를 받음
	// AFTER_COMMIT: 승인이 DB에 확정된 뒤에만 돎 (승인이 롤백되면 분석도 안 함)
	//               확정 전에 돌면 analyzeJokbo가 아직 PENDING으로 보고 "승인된 족보만 분석해요"로 실패함
	// fallbackExecution: 승인 메서드에 트랜잭션이 없어도 돌게
	// @Async: 다른 스레드에서 돎 → 관리자 화면은 분석(20초쯤)을 기다리지 않고 바로 "승인 완료"
	@Async
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void onApproved(JokboApprovedEvent event) {
		Long id = event.getJokboId();
		try {
			Map<String, Object> res = jokboService.analyzeJokbo(id);
			System.out.println("[족보 즉시 분석] " + id + "번 - " + res.get("analyzed")
				+ "/" + res.get("total"));
		} catch(Exception e) {
			// 실패해도 승인은 그대로 유지 (분석만 빠짐)
			e.printStackTrace();
			System.out.println("[족보 즉시 분석] " + id + "번 실패");
		}
	}
}
