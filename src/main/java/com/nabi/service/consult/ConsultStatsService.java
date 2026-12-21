package com.nabi.service.consult;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.AdmissionResultDto;

public interface ConsultStatsService {
	// 합격 결과 등록
	List<Long> regResult(Long memberId, List<AdmissionResultDto> results,
			List<MultipartFile> files, Boolean agree) throws Exception;
	// 합격 결과 목록
	List<AdmissionResultDto> resultList(Long memberId) throws Exception;
	// 합격 결과 캡처 파일 - 올린 본인만
	File captureFile(Long memberId, Long proofId) throws Exception;
	
	// 합격 결과 수정 - 검토 중일 때만, 파일은 바꿀 때만
	void modResult(Long memberId, Long proofId,
			AdmissionResultDto dto, MultipartFile file) throws Exception;
	// 합격 결과 삭제 - 검토 중일 때만
	void delResult(Long memberId, Long proofId) throws Exception;

	// 합격자 통계
	Map<String, Object> statsInfo(Long memberId, String period, String admType,
			String track, Double grade) throws Exception;
	Map<String, Object> statsTrend(Long memberId, String univName,
			String majorName, String admType) throws Exception;
	// 통계 화면 처음 기준 - 목표 화면의 관심 전형 · 희망 계열 첫 번째 값
	Map<String, Object> statsGoal(Long memberId) throws Exception;
	// [통계 상세] 추가: 고른 학과 · 전형 합격자와 나 - 과목군 · 선택과목 · 학생부 비교
	Map<String, Object> statsDetail(Long memberId, String period, String univName,
			String majorName, String admType) throws Exception;
	// [통계 상세] 추가: 위 비교를 AI가 해석
	Map<String, Object> statsComment(Long memberId, String period, String univName,
			String majorName, String admType) throws Exception;
	// [통계 상세] 추가: 학과 합격자 학생부 키워드 + 내 키워드 (수시만)
	Map<String, Object> statsKeywords(Long memberId, String univName,
			String majorName, String admType) throws Exception;
}
