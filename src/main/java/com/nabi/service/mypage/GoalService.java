package com.nabi.service.mypage;

import java.util.List;

public interface GoalService {
	// 학교명 검색 - 중복 없이
	List<String> searchUniv(String keyword) throws Exception;
	// 학과명 검색 - 학교를 고르면 그 학교 학과만 
	List<String> searchMajor(String keyword, String univ) throws Exception;
}
