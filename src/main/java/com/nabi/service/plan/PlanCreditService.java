package com.nabi.service.plan;

import java.util.Map;

/**
 * 플래너에서 쓰는 크레딧. 실제 차감·환불은 CreditUsageService가 하고, 여기서는 언제 얼마를 받을지만 정한다.
 * - 플랜: 저장할 때 1번. 만들기·다시 만들기·초안은 받지 않지만, 저장할 크레딧이 없으면 AI를 부르지 않는다
 * - AI 제안: 개념 카드 + 예제 5문제가 한 세트. [학습 시작]을 누를 때 제안 하나에 1번 선차감하고,
 *   둘 다 저장되면 확정, 하나라도 실패하면 전액 돌려준다 (한 제안은 할 일 하나라서 세트도 하나다)
 * 모자라면 PlanCreditException(402)
 */
public interface PlanCreditService {

	/** 화면용: {"remaining": 보유, "planSaveCost": 플랜 저장, "suggestCost": 제안 하나} */
	Map<String, Object> info(Long memberId);

	/** 플랜을 저장할 크레딧이 있는지만 본다 (차감하지 않는다) */
	void checkPlanSave(Long memberId);

	/** 플랜 저장 차감. 저장과 같은 트랜잭션의 맨 처음에 부른다: 저장이 실패하면 차감도 취소되고, 같은 학생의 저장은 차례로 처리된다 */
	void chargePlanSave(Long memberId);

	/**
	 * 제안 학습 세트 차감. 돌려준 키로 completeSuggest 또는 refundSuggest를 부른다.
	 * 이미 냈으면 null(차감 없음). 서버가 멈춰 끝맺지 못한 차감이 있으면 그것을 이어 쓴다.
	 * conceptMade: 개념 카드가 이미 있는지 (크레딧 기록 없이 있는 카드는 크레딧을 받기 전에 만든 것이라 낸 것으로 본다)
	 */
	String reserveSuggest(Long memberId, Long suggestId, boolean conceptMade);

	/** 지금 [학습 시작]을 누르면 새로 차감하는지 (화면 안내용, 차감하지 않는다) */
	boolean needsSuggestCharge(Long memberId, Long suggestId, boolean conceptMade);

	/** 개념 카드와 문제가 모두 저장된 뒤 차감을 확정한다 (트랜잭션 안에서 부른다) */
	void completeSuggest(Long memberId, String requestKey);

	/** 카드나 문제를 만들지 못했을 때 전액 돌려준다 */
	void refundSuggest(Long memberId, String requestKey);
}
