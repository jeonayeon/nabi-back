package com.nabi.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

public interface PlanMakeService {
	Map<String, List<Map<String, Object>>> getExamList(Long id) throws Exception;
}
