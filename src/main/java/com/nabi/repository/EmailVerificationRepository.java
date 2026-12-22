package com.nabi.repository;

import java.util.Optional;
import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.nabi.entity.EmailVerification;

public interface EmailVerificationRepository
        extends JpaRepository<EmailVerification, Long> {

    Optional<EmailVerification>
        findTopByEmailOrderByCreatedAtDesc(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerification>
        findTopByEmailAndPurposeOrderByCreatedAtDesc(
            String email, String purpose);
}