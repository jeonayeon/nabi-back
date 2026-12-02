package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Study;

public interface StudyRepository extends JpaRepository<Study, Long> {

}
