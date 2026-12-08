package com.nabi.service.mypage;

import java.util.List;

import com.nabi.dto.MockScoreAreaDto;
import com.nabi.dto.MockScoreDto;
import com.nabi.dto.SchoolScoreDto;
import com.nabi.dto.SchoolScoreSubjectDto;

public interface ScoreService {
	 // 내신 성적 등록
	Long regNaesin(Long memberId, List<SchoolScoreSubjectDto> subjects) throws Exception;
	// 모고 수능 성적 등록
	Long regMock(Long memberId, List<MockScoreAreaDto> areas) throws Exception;
	// 내신 + 정시 시험 목록 가져오기
	List<SchoolScoreDto> getNaesinList(Long memberId) throws Exception;
	List<MockScoreDto> getMockList(Long memberId) throws Exception;
	// 내신 전체 평균
	Double naesinTotalAvg(Long memberId) throws Exception;
}

