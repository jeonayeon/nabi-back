package com.nabi.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PlanService {
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception;
	boolean isActive(Long memberId, String type) throws Exception;
	public List<Map<String, Object>> pastPlan(Long memberId, String type) throws Exception;
}
