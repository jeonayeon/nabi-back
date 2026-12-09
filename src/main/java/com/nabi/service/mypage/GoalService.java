package com.nabi.service.mypage;

import java.util.List;

public interface GoalService { 
	// 학교명 검색 - 학과를 고르면 그 학과가 있는 학교만
	List<String> searchUniv(String keyword, String major) throws Exception;
	// 학과명 검색 - 학교를 고르면 그 학교 학과만 
	List<String> searchMajor(String keyword, String univ) throws Exception;
}
