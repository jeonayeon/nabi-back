package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.EmailVerification;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

	Optional<EmailVerification> findTopByEmailOrderByCreatedAtDesc(String email);
}
