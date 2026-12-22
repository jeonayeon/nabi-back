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
	
	// [목표 별] 추가: 상담 판정 표의 별 버튼 - 학교 · 학과 하나를 목표에 넣거나 뺌
	//   이미 목표면 빼고(false), 아니면 맨 뒤에 넣음(true). 칩(전형 · 계열) · 진로는 안 건드림
	boolean toggleUniv(Long memberId, String univ, String major) throws Exception;
}
