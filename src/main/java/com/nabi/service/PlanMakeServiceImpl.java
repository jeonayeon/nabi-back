package com.nabi.service;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.repository.PlanMakeQueryRepository;

@Service
public class PlanMakeServiceImpl implements PlanMakeService {

	@Autowired
	private PlanMakeQueryRepository planMakeQueryRepository;
	
	@Override
	public Map<String, List<Map<String, Object>>> getExamList(Long id) throws Exception {
		return planMakeQueryRepository.findExamSubjectScheduleList(id);
	}

}
