package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.School;

public interface SchoolRepository extends JpaRepository<School, Long> {

}
