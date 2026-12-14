package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Jokbo;



public interface JokboRepository extends JpaRepository<Jokbo, Long> {
	
	List<Jokbo> findBySchool_SchoolId(Long schoolId) throws Exception;

}
