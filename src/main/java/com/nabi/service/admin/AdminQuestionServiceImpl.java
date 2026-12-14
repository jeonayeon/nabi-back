package com.nabi.service.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.nabi.dto.QuestionDto;
import com.nabi.entity.Question;
import com.nabi.repository.QuestionRepository;
import com.nabi.repository.admin.AdminQuestionRepository;
import com.nabi.util.PageInfo;



@Service
public class AdminQuestionServiceImpl implements AdminQuestionService {

	@Autowired
	private QuestionRepository questionRepository;
	
	@Autowired
	private AdminQuestionRepository adminQuestionRepository;
	
	private static final int PAGE_SIZE = 10;
	
	
	// 1. 
	@Override
	public List<QuestionDto> questionList(String keyword, String schoolLevel, Integer gradeLevel, String subjectName,
										  String reviewStatus, PageInfo pageInfo) throws Exception {
		
		// 1. 총 건수
		Long totalCount = adminQuestionRepository.findQuestionCount(keyword, schoolLevel, gradeLevel, subjectName, reviewStatus);
		
		// 2. PageInfo 채우기 (allPage, startPage, endPage, totalCount)
		PageInfo calc = PageInfo.of(pageInfo.getCurPage(), PAGE_SIZE, totalCount);
		pageInfo.setAllPage(calc.getAllPage());
		pageInfo.setStartPage(calc.getStartPage());
		pageInfo.setEndPage(calc.getEndPage());
		pageInfo.setTotalCount(calc.getTotalCount());
		
        // 3. 목록 조회 (모두 가져오면 낭비니깐 해당하는 페이지 정보만 limit 짤라서 가져옴)
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, PAGE_SIZE);
		return adminQuestionRepository.findQuestionListByPaging(keyword, schoolLevel, gradeLevel, subjectName, reviewStatus, pageRequest);
	}

	
	// 2. 
	@Override
	public QuestionDto questionDetail(Long questionId) throws Exception {
		
		Question question = questionRepository.findById(questionId).orElseThrow(()->new Exception("존재하지 않는 문제건입니다."));
		return question.toDto();
	}
	
	
	// 3. 
	@Override
	public Long questionReject(Long questionId, String rejectReason) throws Exception {
		
		Question question = questionRepository.findById(questionId).orElseThrow(()->new Exception("존재하지 않는 문제건입니다."));
		
		question.setReviewStatus("REJECT");
		question.setRejectReason(rejectReason);
		questionRepository.save(question);
		
		return question.getQuestionId();
	}


	@Override
	public Long questionApprove(Long questionId) throws Exception {
		
		Question question = questionRepository.findById(questionId).orElseThrow(()->new Exception("존재하지 않는 문제건입니다."));
		
		question.setReviewStatus("APPROVE");
		questionRepository.save(question);
		
		return question.getQuestionId();
	}

}
