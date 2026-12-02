package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {

}
