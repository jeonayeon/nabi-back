package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 학습 제안 할 일의 예제 문제 풀기 (내신·정시 공통).
 * 문제 만들기·불러오기 → 제출·채점 → 결과. 개념 카드는 PlanMakeService에 있다.
 */
public interface PlanStudyService {
	// 학습 세트(개념 카드 + 예제 5문제) 상태: made(카드), problemsMade, making(만드는 중), canMake, needCredit(시작하면 새로 차감), planType, title
	Map<String, Object> setState(Long memberId, Long studyId) throws Exception;
	// [학습 시작]: 세트에 없는 것을 만든다. 크레딧을 선차감하고 개념 카드와 문제를 차례로 만들며, 둘 다 끝날 때까지 기다린다.
	// 둘 다 저장되면 확정, 하나라도 실패하면 전액 환불. 이미 낸 세트는 차감하지 않는다. 카드를 새로 만들었으면 true
	boolean startSet(Long memberId, Long studyId) throws Exception;
	// 예제 5문제를 만들어 study_problem에 저장한다. 개념 카드가 있어야 한다. 크레딧은 받지 않으므로 세트(beginSet)에서만 부른다. 이미 있으면 false
	boolean prepareProblems(Long studyId) throws Exception;
	// 화면용 예제 5문제: 본인 할 일인지 확인하고 저장본을 준다. 만드는 중이면 기다린다. 정답·해설·힌트는 보내지 않는다
	Map<String, Object> getProblems(Long memberId, Long studyId) throws Exception;
	// 처음 풀기(FIRST) 제출: 답을 저장하고 채점한 뒤 AI 한 줄 진단을 붙여 결과를 준다. 이미 제출했으면 저장된 결과를 준다
	// answers: [{studyProblemId, choice}] — choice는 0부터, null이면 모르겠어요, 목록에 없는 문제는 안 푼 것
	Map<String, Object> submit(Long memberId, Long studyId, List<Map<String, Object>> answers, Integer elapsedSec) throws Exception;
	// 결과 화면: 마지막으로 제출한 처음 풀기의 점수·문제별 결과·진단. 제출 전이면 submitted=false
	Map<String, Object> getResult(Long memberId, Long studyId) throws Exception;
	// 다시 풀기 화면: 마지막으로 제출한 시도에서 틀린(모르겠어요·안 풂 포함) 문제와 힌트 3단계. 정답은 보내지 않는다
	Map<String, Object> getRetry(Long memberId, Long studyId) throws Exception;
	// 다시 풀기 제출(RETRY 시도로 저장): 맞았는지와 고른 답의 실수만 알려 준다. 정답은 해설 보기에서
	// answers: [{studyProblemId, choice}] (choice null = 모르겠어요, 없는 문제는 안 풂), hintLevels: {studyProblemId: 0~3}
	Map<String, Object> submitRetry(Long memberId, Long studyId, List<Map<String, Object>> answers,
			Map<String, Object> hintLevels, Integer elapsedSec) throws Exception;
	// 문제 화면에서 AI에게 묻기. reveal false면 정답은 알려 주지 않고 푸는 방향만, true(해설을 연 뒤)면 정답과 까닭까지. 저장하지 않는다
	Map<String, Object> askProblem(Long memberId, Long studyId, Long studyProblemId, String question, Integer pick, boolean reveal, Object history) throws Exception;
	// 해설 화면: 문제마다 정답·풀이와 처음 답·마지막 답. 정답은 화면이 [해설 보기]를 누른 뒤에 보여 준다
	Map<String, Object> getReview(Long memberId, Long studyId) throws Exception;
	// 학습 마치기: 처음 풀기에서 맞히지 못한 예제를 오답노트(wrong_note)에 넣는다. 다시 풀어 맞힌 문제는 RESOLVED.
	// 이미 넣은 문제는 새로 넣지 않고 상태·다시 푼 횟수만 맞춘다. 팀원의 오답노트 저장(WrongNoteSaveService)과는 따로 동작한다
	Map<String, Object> saveWrongNotes(Long memberId, Long studyId) throws Exception;
	//할 일 날짜 바꾸기
	void changeStudyDay(Long memberId, Long studyId, LocalDate day) throws Exception;
	//플랜에서 제거하기
	void deleteStudy(Long memberId, Long studyId) throws Exception;
	
}
