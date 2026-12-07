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
}
