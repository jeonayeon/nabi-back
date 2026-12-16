package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.Map;

/**
 * 끝난 플랜 보기: 종료 요약(정의서 END-01)과 지난 플랜 보기(7번). 내신·정시 같은 모양.
 * 요약은 저장하지 않고 할 일(study)에서 계산한다 (DB 설계 2026-11-23: plan_result 삭제)
 * 모든 값은 끝낸 날까지만 센다. 일찍 끝내도 남아 있는 그 뒤 할 일은 보이지도 세지도 않는다
 */
public interface PlanEndService {

	/**
	 * 끝난 플랜 하나의 요약. 내 플랜이고 종류(type)가 맞아야 하며, 진행 중이면 막는다
	 * 응답: planId, name, startDate, endDate, endedDate, earlyEnd, dayDone, dayTotal,
	 *       checked, total, rate, suggestChecked, suggestTotal, subjects[{code, name, checked, total, rate}]
	 */
	Map<String, Object> summary(Long memberId, String type, Long planId) throws Exception;

	/**
	 * 지난 플랜 보기: summary 전부 + 주차 목록
	 * weeks[{weekNo, weekStart, weekEnd, checked, total, rate}] (1주차는 시작일이 속한 주의 월요일부터)
	 */
	Map<String, Object> past(Long memberId, String type, Long planId) throws Exception;

	/**
	 * 지난 플랜의 한 주 할 일 (weekStart는 그 주 월요일)
	 * 응답: weekNo, weekStart, weekEnd, firstDay, lastDay(이 날짜 밖은 플랜 기간이 아님),
	 *       studyList[{studyId, subject, category, title, studyDate, estMinutes, checked}]
	 */
	Map<String, Object> pastWeek(Long memberId, String type, Long planId, LocalDate weekStart) throws Exception;
}
