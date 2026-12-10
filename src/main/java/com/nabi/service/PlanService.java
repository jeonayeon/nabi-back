package com.nabi.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PlanService {
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception;
	boolean isActive(Long memberId, String type) throws Exception;
	public List<Map<String, Object>> pastPlan(Long memberId, String type) throws Exception;
	public Long planEnd(Long memberId, Long planId, String type) throws Exception;
	/** 할 일 체크/해제: 로그인한 사람의 진행 중 플랜(type)의 활성 할 일만, 보낸 값으로 저장 */
	public Long check(Long memberId, Long studyId, boolean checked, String type) throws Exception;
	/** 할 일 상세: 로그인한 사람의 활성 할 일(type 플랜) 하나와 같은 날 할 일 목록. 끝난 플랜도 볼 수 있다 */
	public Map<String, Object> todoDetail(Long memberId, Long studyId, String type) throws Exception;
}
