package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.StudyAnswer;

public interface StudyAnswerRepository extends JpaRepository<StudyAnswer, Long> {

	// 시도 하나의 답을 문제 번호 순서로
	List<StudyAnswer> findByAttempt_AttemptIdOrderByStudyProblem_ProblemNo(Long attemptId);

	// 할 일의 제출한 답 전부 (처음 풀기·다시 풀기, 오래된 시도부터). 해설 화면에서 처음 답과 마지막 답을 고른다
	List<StudyAnswer> findByAttempt_Study_StudyIdAndAttempt_SubmittedAtIsNotNullOrderByAttempt_AttemptId(Long studyId);

}
