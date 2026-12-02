package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Subject;

public interface SubjectRepository extends JpaRepository<Subject, String> {

}
