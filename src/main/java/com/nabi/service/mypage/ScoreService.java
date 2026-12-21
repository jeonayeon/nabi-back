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
	// 국영수 과목별 평균: {"naesin": {"국어": 1.5, "영어": null, "수학": 2.0}, "mock": {...}}
	java.util.Map<String, Object> subjectAvg(Long memberId) throws Exception;
	// 상세 보기
	List<SchoolScoreSubjectDto> getNaesinDetail(Long memberId, Long scoreId) throws Exception;
	List<MockScoreAreaDto> getMockDetail(Long memberId, Long mockId) throws Exception;
	// 수정
	void modifyNaesin(Long scoreId, Long memberId, SchoolScoreDto schoolScoreDto) throws Exception;
	void modifyNaesinSubject(Long subjectScoreId, Long memberId, SchoolScoreSubjectDto schoolScoreSubjectDto) throws Exception;
	void modifyMock(Long mockeId, Long memberId, MockScoreDto mockScoreDto) throws Exception;
	void modifyMockSubject(Long areaScoreId, Long memberId, MockScoreAreaDto areaDto) throws Exception;
	// 수정에 있는 추가
	Long regNaesinSubject(Long memberId, SchoolScoreSubjectDto subjectDto) throws Exception;
	Long regMockSubject(Long memberId, MockScoreAreaDto areaDto) throws Exception;
	
	// 삭제
	void deleteNaesin(Long scoreId, Long memberId) throws Exception;
	void delteNaesinSubject(Long subjectScoreId, Long memberId) throws Exception;
	void deleteMock(Long mockId, Long memberId) throws Exception;
	void delteMockSubject(Long areaScoreId, Long memberId) throws Exception;
}

