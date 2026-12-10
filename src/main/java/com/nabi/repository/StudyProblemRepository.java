package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.StudyProblem;

public interface StudyProblemRepository extends JpaRepository<StudyProblem, Long> {

	// 한 할 일의 문제 묶음(origin: EXAMPLE 등)을 번호 순서로
	List<StudyProblem> findByStudy_StudyIdAndOriginOrderByProblemNo(Long studyId, String origin);

}
