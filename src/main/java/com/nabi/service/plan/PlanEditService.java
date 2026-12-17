package com.nabi.service.plan;

import java.util.Map;

/** 플랜 수정하기. 할 일 · 학습 제안 탭의 제안 목록과 [저장하기] */
public interface PlanEditService {

	/** 플랜에 넣을 수 있는 제안 목록: {planId, suggestions: [{suggestId, subject, title, reason, estMinutes}]} */
	Map<String, Object> suggestions(Long memberId, String type) throws Exception;

	/**
	 * 화면에 모아 둔 수정을 한 번에 저장한다. 하나라도 실패하면 모두 저장하지 않는다
	 * body: {planId, removes: [studyId], moves: [{studyId, day}], adds: [할 일 추가와 같은 값],
	 *        suggests: [{suggestId, studyDate, estMinutes, memo}],
	 *        minutes: [{studyId, minutes}], paces: [{subject, kind, factor}],
	 *        items: [{key, itemId, subject, itemType, name, scopeText}]}   itemId가 없으면 새 교재. adds의 itemKey가 이 key를 가리킨다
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

	/**
	 * 상황 버튼의 목록과 계산. 저장하지 않고 결과만 돌려준다. 화면이 받은 값을 수정 목록에 쌓는다
	 * body: {planId, kind, todo, structure, ...}   todo와 structure는 아직 저장하지 않은 수정. 이것까지 들어간 상태에서 계산한다
	 * - LATE(밀렸어요) · TODAY(오늘 시간이 없어요): ids가 없으면 {tasks}, 있으면 {fill, extra} 각각 {moves: [{studyId, day, task}], left: [studyId]}
	 * - RANGE(범위가 바뀌었어요): range가 없으면 {items}, 있으면 {per, fill, extra} 각각 {tasks, rangeText, leftText}
	 * - PACE(시간이 안 맞아요): step이 없으면 {paces}, 있으면 {factor, minutes, moves, over, ...}
	 * fill은 빈 시간에만 넣은 결과, extra는 하루 30분까지 더 넣은 결과
	 */
	Map<String, Object> situation(Long memberId, String type, Map<String, Object> body) throws Exception;
}
