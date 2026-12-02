package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Consult;

public interface ConsultRepository extends JpaRepository<Consult, Long> {

}
