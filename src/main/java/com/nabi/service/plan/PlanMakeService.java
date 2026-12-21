package com.nabi.service.plan;

import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

public interface PlanMakeService {
	// planType: NAESIN 또는 JEONGSI. 컨트롤러가 정해서 넘긴다 (요청 본문의 값은 쓰지 않는다)
	List<Map<String, Object>> getExamList(Long id, String planType) throws Exception;
	Map<String, Object> fill(Map<String, Object> data, String planType) throws Exception;
	Map<String, Object> toc(List<MultipartFile> photos, String subject, String bookTitle, String bookType) throws Exception;
	Map<String, Object> interpret(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> ratio(Map<String, Object> body) throws Exception;
	Map<String, Object> needTime(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> plan(Map<String, Object> body, String planType) throws Exception;
	// 과목별 플랜의 날짜별 할 일 (과목끼리 시간을 나누거나 제안을 넣기 전)
	Map<String, Object> planDays(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> labelItems(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> suggest(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> allocateDays(Map<String, Object> body) throws Exception;
	Map<String, Object> describeIssues(Map<String, Object> body, String planType) throws Exception;
	Map<String, Object> draft(Map<String, Object> body, String planType) throws Exception;
	// 레벨테스트 학습 제안 반영을 위한 회원 정보 전달
	Map<String, Object> draft(Map<String, Object> body, Long memberId, String planType) throws Exception;
	Map<String, Object> allocateSlots(Map<String, Object> body) throws Exception;
	Map<String, Object> confirm(Map<String, Object> req, Long memberId, String planType) throws Exception;
	// 제안 할 일(studyId)의 개념 카드: 저장된 게 있으면 그대로, 없으면 AI로 만들어 제안에 저장한다
	// 내신·정시 공통: 플랜 종류는 할 일(study)의 플랜에서 읽는다
	Map<String, Object> makeConcept(Long memberId, Long studyId) throws Exception;
	// 개념 화면에 들어올 때: 카드가 이미 있는지(made), 새로 만들 수 있는지(canMake). AI를 부르지 않는다
	Map<String, Object> conceptState(Long memberId, Long studyId) throws Exception;
	// 개념 화면에서 직접 쓴 질문에 답한다. 저장하지 않는다
	Map<String, Object> askConcept(Long memberId, Long studyId, String question, Object history) throws Exception;
	// 개념 카드가 없으면 만든다. 이미 있으면 false. 만들 때 플랜 주인의 크레딧을 쓰므로 학생 모르게 미리 부르지 않는다
	boolean prepareConcept(Long studyId) throws Exception;
	// 예제 문제 만들기·불러오기·제출·결과는 PlanStudyService로 옮겼다

	// 기존 시그니처: 내신(NAESIN)으로 처리한다
	default List<Map<String, Object>> getExamList(Long id) throws Exception { return getExamList(id, "NAESIN"); }
	default Map<String, Object> fill(Map<String, Object> data) throws Exception { return fill(data, "NAESIN"); }
	default Map<String, Object> interpret(Map<String, Object> body) throws Exception { return interpret(body, "NAESIN"); }
	default Map<String, Object> plan(Map<String, Object> body) throws Exception { return plan(body, "NAESIN"); }
	default Map<String, Object> labelItems(Map<String, Object> body) throws Exception { return labelItems(body, "NAESIN"); }
	default Map<String, Object> suggest(Map<String, Object> body) throws Exception { return suggest(body, "NAESIN"); }
	default Map<String, Object> describeIssues(Map<String, Object> body) throws Exception { return describeIssues(body, "NAESIN"); }
	default Map<String, Object> draft(Map<String, Object> body) throws Exception { return draft(body, "NAESIN"); }
	default Map<String, Object> confirm(Map<String, Object> req, Long memberId) throws Exception { return confirm(req, memberId, "NAESIN"); }

}
