package com.nabi.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

public interface PlanMakeService {
	List<Map<String, Object>> getExamList(Long id) throws Exception;
	Map<String, Object> fill(Map<String, Object> data) throws Exception;
}
