package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecognitionJob;

public interface RecognitionJobRepository extends JpaRepository<RecognitionJob, Long> {

}
