package com.nabi.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.repository.PlanMakeQueryRepository;
import com.nabi.util.PythonClient;

@Service
public class PlanMakeServiceImpl implements PlanMakeService {

	@Autowired
	private PlanMakeQueryRepository planMakeQueryRepository;
	
	@Autowired
	private PythonClient pythonClient;
	
	@Override
	public List<Map<String, Object>> getExamList(Long id) throws Exception {
		return planMakeQueryRepository.findExamSubjectScheduleList(id);
	}

	@Override
	public Map<String, Object> fill(Map<String, Object> data) throws Exception {
	    Map<String, Object> body = new HashMap<>();
	    body.put("planType", data.get("planType"));
	    body.put("subjects", List.of("KOR", "ENG", "MATH"));
	    body.put("fallbackSubject", data.get("fallbackSubject"));
	    body.put("text", data.get("text"));
	    
	    List<String> selected = (List<String>) data.get("selectedSubjects");


	    Map<String, Object> result = pythonClient.post("/fill", body);

	    List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
	    
	    List<Map<String, Object>> kept = new ArrayList<>();
	    Set<String> skipped = new LinkedHashSet<>();

	    for (Map<String, Object> row : rows) {
	        String subject = (String) row.get("subject");
	        if (selected.contains(subject)) kept.add(row);
	        else skipped.add(subject);
	    }

	    result.put("rows", kept);
	    result.put("skippedSubjects", new ArrayList<>(skipped));
	    return result;
	}

}
