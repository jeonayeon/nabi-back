package com.nabi.service.consult;

import java.util.List;
import java.util.Map;

public interface ConsultChatService {
	// 첫 상담 답변 - 표 + 요약, 이미 있으면 저장된 거 반환
	Map<String, Object> makeReport(Long memberId, Long consultId) throws Exception;
	// 상담 상세
	Map<String, Object> getDetail(Long memberId, Long consultId) throws Exception;
	// 내 상담 목록 - 최신순
	List<Map<String, Object>> getList(Long memberId, String type) throws Exception;
	// 이어지는 대화 - 질문 저장 → ai 답변 → 저장
	Map<String, Object> sendChat(Long memberId, Long consultId, String question) throws Exception;
	// 상담 끝내기 - 전체 대화 요약, summary 저장, 끝난 시간 기록
	Map<String, Object> endConsult(Long memberId, Long consultId) throws Exception;
}
