package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.StudyAttempt;

public interface StudyAttemptRepository extends JpaRepository<StudyAttempt, Long> {

	// 할 일의 제출한 시도 중 마지막 것 (attemptType: FIRST / RETRY)
	Optional<StudyAttempt> findFirstByStudy_StudyIdAndAttemptTypeAndSubmittedAtIsNotNullOrderByAttemptNoDesc(Long studyId, String attemptType);

	// 할 일의 마지막으로 제출한 시도 (처음 풀기·다시 풀기 상관없이). 다시 풀기는 여기서 틀린 문제만 푼다
	Optional<StudyAttempt> findFirstByStudy_StudyIdAndSubmittedAtIsNotNullOrderByAttemptIdDesc(Long studyId);

	// 다시 풀기 몇 번째인지 셀 때
	long countByStudy_StudyIdAndAttemptType(Long studyId, String attemptType);

}
