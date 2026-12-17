package com.nabi.service.jokbo;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.util.PageInfo;

public interface JokboService {
	// 보유 중인 족보
	Map<String, Object> ownedList(Long memberId, PageInfo pageInfo) throws Exception;
	// 족보 보기, 팝업 정보 -년도 학기 중간/기말 과목 학교 장수
	Map<String, Object> ownedInfo(Long memberId, Long jokboId) throws Exception;
	// 이미지 파일
	File pageFile(Long memberId, Long jokboId, Integer no) throws Exception;
	// 족보 PDF - {name: 파일 이름, pdf: PDF 바이트} (산 사람·올린 사람만)
	Map<String, Object> downloadPdf(Long memberId, Long jokboId) throws Exception;

	// 족보 리스트 - 학교 범위, 학교 이름, 연도, 시험 구분, 학년, 학기, 과목 검색
	Map<String, Object> jokboList(
			Long memberId, boolean mySchool, String schoolName,
			Integer year, List<String> exam, List<Integer> grade,
			List<String> subject, PageInfo pageInfo) throws Exception;
	// 족보 구매
	Map<String, Object> buyJokbo(Long memberId, Long jokboId) throws Exception;
	// 내가 올린 족보
	Map<String, Object> mineList(Long memberId, PageInfo pageInfo) throws Exception;
	// 시험지 올리기 모달 - 내 학교 이름
		Map<String, Object> uploadInfo(Long memberId) throws Exception;
	// 시험지 올리기 - 이미지 저장 + 족보 한 줄 (검토 중)
	Map<String, Object> uploadJokbo(Long memberId, String subjectCode,
			String subject, Integer grade, Integer semester,
			String examType, Integer year, List<MultipartFile> files) throws Exception;
	 
	// 문항 인식 - 처음이면 AI 인식 후 저장, 이미 했으면 저장된 결과
	Map<String, Object> recognize(Long memberId, Long jokboId) throws Exception;
	// 확인 모달 저장 - 유형·내 답·정답
	Map<String, Object> confirmItems(Long memberId, Long jokboId,
			List<Map<String, Object>> items) throws Exception;
	// 작성 중 취소 - 사진·문항·답까지 전부 삭제
	void cancelDraft(Long memberId, Long jokboId) throws Exception;
	
	// 족보 하나 분석 - 단원·유형·서술형 주제·난이도·오답 원인 (승인된 족보만)
	Map<String, Object> analyzeJokbo(Long jokboId) throws Exception;
	// 경향 새로고침 - 우리 학교의 분석 안 된 승인 족보 전부 분석
	Map<String, Object> analyzePending(Long memberId) throws Exception;
	// 출제 · 오답 경향 - exam: "2-FINAL" (null이면 전체 시험)
	Map<String, Object> trend(Long memberId, String subjectCode, Integer grade, String exam) throws Exception;

	// 족보 답지 이미지 - PDF 정답 페이지와 같은 모양 (산 사람 · 올린 사람만)
	byte[] answerImage(Long memberId, Long jokboId) throws Exception;
	
	// 자동 경향 분석 - 승인됐지만 아직 분석 안된 족보들
	List<Long> unanalyzedIds() throws Exception;
}
