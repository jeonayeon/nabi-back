package com.nabi.service.plan;

import java.util.Map;

/** 플랜 수정하기. 할 일 · 학습 제안 탭의 제안 목록과 [저장하기] */
public interface PlanEditService {

	/** 플랜에 넣을 수 있는 제안 목록: {planId, suggestions: [{suggestId, subject, title, reason, estMinutes}]} */
	Map<String, Object> suggestions(Long memberId, String type) throws Exception;

	/**
	 * 화면에 모아 둔 수정을 한 번에 저장한다. 하나라도 실패하면 모두 저장하지 않는다
	 * body: {planId, removes: [studyId], moves: [{studyId, day}], adds: [할 일 추가와 같은 값],
	 *        suggests: [{suggestId, studyDate, estMinutes, memo}]}
	 * 응답: {removed, moved, added, suggested} 저장한 개수
	 */
	Map<String, Object> save(Long memberId, String type, Map<String, Object> body) throws Exception;

	/** 플랜 구조 탭의 지금 값: {planId, dayMinutes, offWeekdays, offRanges, ratio, aiRatio, exams} */
	Map<String, Object> structure(Long memberId, String type) throws Exception;

	/**
	 * 플랜 구조를 바꾸면 할 일이 어떻게 바뀌는지 미리 본다 (저장하지 않는다)
	 * body: {planId, from: "TODAY" | "NEXT_MONDAY", structure: {dayMinutes, offWeekdays, offRanges, ratio},
	 *        todo: {removes, moves, adds, suggests}}   todo는 할 일 탭에서 고친 것 (save와 같은 값, 없어도 된다)
	 * 응답: {from, days, added, removed, moved, resized, moves: [{subject, title, from, to}], over: [{date, minutes, off}]}
	 */
	Map<String, Object> previewStructure(Long memberId, String type, Map<String, Object> body) throws Exception;

	/** [확정하기]. body와 응답은 previewStructure와 같다 */
	Map<String, Object> saveStructure(Long memberId, String type, Map<String, Object> body) throws Exception;
}
