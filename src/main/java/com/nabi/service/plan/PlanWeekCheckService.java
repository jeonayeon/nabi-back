package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 월요일 주간 점검 (정의서 CHK-01, 프롬프트 11번).
 * 지난주(월~일) 결과로 이번 주 조정 제안을 만들어 plan_week_check에 저장하고, 학생이 고른 제안만 플랜에 적용한다.
 */
public interface PlanWeekCheckService {

	/** 이번 주 점검을 열어야 하는지: 지난주가 플랜 기간 안이고, 이번 주 점검이 아직 없거나 PENDING이면 true */
	boolean isDue(Long planId, LocalDate planStart, LocalDate planEnd);

	/**
	 * 점검 화면 데이터. 이번 주 점검이 없으면 지난주 결과를 모아 AI(파이썬 /weekCheck)로 만들어 저장한 뒤 돌려준다.
	 * 플랜 첫 주처럼 지난주가 없으면 available=false
	 */
	Map<String, Object> show(Long memberId, String type) throws Exception;

	/** [적용하기]: ids(RATIO, ADD, DROP, CARRY 중 고른 것)만 플랜에 적용하고 APPLIED로 바꾼다 */
	Map<String, Object> apply(Long memberId, String type, Long checkId, List<String> ids) throws Exception;

	/** [그대로 두기]: 아무것도 바꾸지 않고 KEPT로 바꾼다 */
	Map<String, Object> keep(Long memberId, String type, Long checkId) throws Exception;
}
