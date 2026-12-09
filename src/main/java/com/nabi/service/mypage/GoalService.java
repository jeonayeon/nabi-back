package com.nabi.service.mypage;

import java.util.List;

import com.nabi.dto.GoalDto;

public interface GoalService { 
	// 학교명 검색 - 학과를 고르면 그 학과가 있는 학교만
	List<String> searchUniv(String keyword, String major) throws Exception;
	// 학과명 검색 - 학교를 고르면 그 학교 학과만 
	List<String> searchMajor(String keyword, String univ) throws Exception;
	
	// 내 목표 불러오기 - 없으면 null
	GoalDto getGoal(Long memberId) throws Exception;
	// 목표 저장 - 있으면 수정, 없으면 새로 추가 (칩 + 목표 학교 통째로)
	void saveGoal(Long memberId, GoalDto goalDto) throws Exception;
}
