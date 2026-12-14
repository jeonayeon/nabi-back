package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.QuestionDto;
import com.nabi.util.PageInfo;



public interface AdminQuestionService {
	
	// 1. 
	List<QuestionDto> questionList(String keyword, String schoolLevel, Integer gradeLevel, String subjectName, String reviewStatus, PageInfo pageInfo) throws Exception;

	// 2. 
	QuestionDto questionDetail(Long questionId) throws Exception;
	
	// 3.
	Long questionReject(Long questionId, String rejectReason) throws Exception;
	Long questionApprove(Long questionId) throws Exception;
}
