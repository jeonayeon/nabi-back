package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ProblemSubmission;

public interface ProblemSubmissionRepository extends JpaRepository<ProblemSubmission, Long> {

}
