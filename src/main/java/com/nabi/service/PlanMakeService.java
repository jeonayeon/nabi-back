package com.nabi.service;

import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

public interface PlanMakeService {
	List<Map<String, Object>> getExamList(Long id) throws Exception;
	Map<String, Object> fill(Map<String, Object> data) throws Exception;
	Map<String, Object> toc(List<MultipartFile> photos, String subject, String bookTitle, String bookType) throws Exception;
	Map<String, Object> interpret(Map<String, Object> body) throws Exception;
	Map<String, Object> ratio(Map<String, Object> body) throws Exception;
	Map<String, Object> plan(Map<String, Object> body) throws Exception;
	Map<String, Object> labelItems(Map<String, Object> body) throws Exception;
	Map<String, Object> suggest(Map<String, Object> body) throws Exception;
	Map<String, Object> allocateDays(Map<String, Object> body) throws Exception;
	Map<String, Object> describeIssues(Map<String, Object> body) throws Exception;
	Map<String, Object> draft(Map<String, Object> body) throws Exception;
	Map<String, Object> allocateSlots(Map<String, Object> body) throws Exception;
	Map<String, Object> confirm(Map<String, Object> req, Long memberId) throws Exception;
	
}
