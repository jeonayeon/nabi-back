package com.nabi.service;

import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

public interface PlanMakeService {
	// planType: NAESIN 또는 JEONGSI. 컨트롤러가 정해서 넘긴다 (요청 본문의 값은 쓰지 않는다)
	List<Map<String, Object>> getExamList(Long id, String planType) throws Exception;
	Map<String, Object> fill(Map<String, Object> data, String planType) throws Exception;
	Map<String, Object> toc(List<MultipartFile> photos, String subject, String bookTitle, String bookType) throws Exception;
	Map<String, Object> interpret(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> ratio(Map<String, Object> body) throws Exception;
	Map<String, Object> plan(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> labelItems(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> suggest(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> allocateDays(Map<String, Object> body) throws Exception;
	Map<String, Object> describeIssues(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> draft(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> allocateSlots(Map<String, Object> body) throws Exception;
	Map<String, Object> confirm(Map<String, Object> req, Long memberId, String planType) throws Exception;

	// 기존 시그니처: 내신(NAESIN)으로 처리한다
	default List<Map<String, Object>> getExamList(Long id) throws Exception { return getExamList(id, "NAESIN"); }
	default Map<String, Object> fill(Map<String, Object> data) throws Exception { return fill(data, "NAESIN"); }
	default Map<String, Object> interpret(Map<String, Object> body) throws Exception { return interpret(body, "NAESIN"); }
	default Map<String, Object> plan(Map<String, Object> body) throws Exception { return plan(body, "NAESIN"); }
	default Map<String, Object> labelItems(Map<String, Object> body) throws Exception { return labelItems(body, "NAESIN"); }
	default Map<String, Object> suggest(Map<String, Object> body) throws Exception { return suggest(body, "NAESIN"); }
	default Map<String, Object> describeIssues(Map<String, Object> body) throws Exception { return describeIssues(body, "NAESIN"); }
	default Map<String, Object> draft(Map<String, Object> body) throws Exception { return draft(body, "NAESIN"); }
	default Map<String, Object> confirm(Map<String, Object> req, Long memberId) throws Exception { return confirm(req, memberId, "NAESIN"); }

}
