package com.nabi.service.jokbo;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class JokboAutoAnalyzer {
	/**
	 * 족보 경향 자동 분석
	 * - 관리자가 족보를 승인하면, 다음 실행 때(최대 10분 안에) 알아서 분석됨 → 새로고침 안 눌러도 됨
	 * - 서비스와 다른 클래스라서 analyzeJokbo가 족보마다 따로 트랜잭션으로 돎
	 *   (하나 실패해도 앞에서 분석한 족보는 저장된 채로 남음)
	 */
	
	@Autowired
	private JokboService jokboService;
	
	// 분석해도 결과가 0개였거나 실패한 족보 - 서버 켜져 있는 동안은 다시 안 돌림
	// (LLM 비용이 10분마다 계속 나가는 것 방지, 서버 다시 켜면 한 번 더 시도)
	private final Set<Long> skip = ConcurrentHashMap.newKeySet();
			
	// 서버 켜고 1분 뒤 처음 실행, 그 뒤로는 "끝난 시점부터" 10분마다
	// fixedDelay라서 분석이 10분 넘게 걸려도 두 번 겹쳐 돌지 않음
	@Scheduled(initialDelay = 60 * 1000, fixedDelay = 10 * 60 * 1000)
	public void run() {
		try {
			List<Long> ids = jokboService.unanalyzedIds();
			// 돌 때마다 한 줄 - 스케줄러가 살아 있는지 콘솔로 확인용
			System.out.println("[족보 자동 분석] 확인 - 분석할 족보 " + ids.size() + "개"
					+ (skip.isEmpty() ? "" : " (건너뜀 " + skip.size() + "개)"));

			for(Long id : ids) {
				if(skip.contains(id)) continue;
				try {
					Map<String, Object> res = jokboService.analyzeJokbo(id);
					// 분석된 문항이 0개면 다음에도 똑같을 가능성이 커서 건너뜀 목록에
					if(((Number) res.get("analyzed")).intValue() == 0) skip.add(id);
					System.out.println("[족보 자동 분석] " + id + "번 - " + res.get("analyzed") + "/" + res.get("total"));
				} catch(Exception e) {
					e.printStackTrace();
					skip.add(id); // 실패한 족보는 이번 서버 실행 동안 다시 안 함
				}
			}
		} catch(Exception e) {
			e.printStackTrace(); // 목록 조회 실패 - 다음 10분 뒤 다시 시도
		}
	}
	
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
			// 실패해도 그대로 둠 - 10분 스케줄러가 다시 잡아서 분석함 (안전장치)
			e.printStackTrace();
			System.out.println("[족보 즉시 분석] " + id + "번 실패 - 스케줄러가 다시 시도");
		}
	}
}
