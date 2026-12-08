package com.nabi.service.mypage;

import java.util.List;

import com.nabi.dto.MockScoreAreaDto;
import com.nabi.dto.SchoolScoreSubjectDto;

public interface ScoreService {
	 // 내신 성적 등록
	Long regNaesin(Long memberId, List<SchoolScoreSubjectDto> subjects) throws Exception;
	// 모고 수능 성적 등록
	Long regMock(Long memberId, List<MockScoreAreaDto> areas) throws Exception;
}

