package com.nabi.service.plan;

/**
 * 플래너 AI 호출의 기능 코드 (ai_call_log.ai_fn_id → feature_policy.feature_code)
 * - feature_policy에 같은 코드의 행이 있어야 기록이 저장됨 (없으면 콘솔에 "[AI 기록 실패]"만 찍고 기능은 계속)
 * - 공용 DB 정책(2026-12-18)에 맞춰 두 코드로 나눔
 *   PLANNER(플래너 생성): 플랜 하나를 만드는 데 드는 호출 모두 + 주간 점검
 *   RECOMMEND(맞춤 문제 추천): 학습 제안 하나의 개념 카드 + 예제 문제 세트, 그 안의 묻기·진단
 * - 상수 이름은 호출하는 곳을 그대로 두려고 남겨 둠
 */
public final class PlanAiFeature {

	private PlanAiFeature() {
	}

	/** 플랜 입력 돕기: fill, TocPhoto, interpret, needTime, ratio */
	public static final String INPUT = "PLANNER";

	/** 플랜 초안 만들기: plan, label, studyNote, issues */
	public static final String MAKE = "PLANNER";

	/** AI 학습 제안 (범위·족보·약점·유사 문제): suggest, jokboRead, jokboMatch */
	public static final String SUGGEST = "PLANNER";

	/** 학습 제안 학습: concept, problems, diagnose, studyAsk */
	public static final String STUDY = "RECOMMEND";

	/** 주간 점검: weekCheck */
	public static final String WEEKCHECK = "PLANNER";
}
