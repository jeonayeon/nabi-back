package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ConsultMessage;

public interface ConsultMessageRepository extends JpaRepository<ConsultMessage, Long> {

}
