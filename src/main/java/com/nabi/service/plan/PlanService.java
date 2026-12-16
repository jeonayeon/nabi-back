package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PlanService {
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception;
	/** 월간: date가 속한 달의 달력 범위(첫 주 월요일~마지막 주 일요일). 응답은 week와 같고 monthStart/monthEnd가 더 있다 */
	public Map<String, Object> month(Long memberId, String type, LocalDate date) throws Exception;
	boolean isActive(Long memberId, String type) throws Exception;
	public List<Map<String, Object>> pastPlan(Long memberId, String type) throws Exception;
	public Long planEnd(Long memberId, Long planId, String type) throws Exception;
	/** 할 일 체크/해제: 로그인한 사람의 진행 중 플랜(type)의 활성 할 일만, 보낸 값으로 저장 */
	public Long check(Long memberId, Long studyId, boolean checked, String type) throws Exception;
	/** 할 일 상세: 로그인한 사람의 활성 할 일(type 플랜) 하나와 같은 날 할 일 목록. 끝난 플랜도 볼 수 있다 */
	public Map<String, Object> todoDetail(Long memberId, Long studyId, String type) throws Exception;
	/** 할 일 메모 저장: 로그인한 사람의 진행 중 플랜(type)의 활성 할 일만. 앞뒤 공백을 지우고, 비면 null로 저장. 저장한 메모를 돌려준다 */
	public String saveMemo(Long memberId, Long studyId, String memo, String type) throws Exception;
	/** 할 일 직접 추가: 로그인한 사람의 진행 중 플랜(type)에. body는 subject, kind, title, studyDate, estMinutes, memo. 만든 할 일을 주간 목록 모양으로 돌려준다 */
	public Map<String, Object> addStudy(Long memberId, Map<String, Object> body, String type) throws Exception;
}
