package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.SubmittedQuestion;

public interface SubmittedQuestionRepository extends JpaRepository<SubmittedQuestion, Long> {

}
