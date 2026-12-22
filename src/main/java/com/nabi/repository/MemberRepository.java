package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {

    // 로그인 ID로 회원 조회
    Optional<Member> findByLoginId(String LoginId);

    // 관리자 찾기 - 알림
    List<Member> findByRole(String role);

    // 이름 및 이메일로 회원 조회
    Optional<Member> findByNameAndEmail(String name, String email);

    // 이메일로 회원 조회 (소셜 계정 연동용)
    Optional<Member> findByEmail(String email);

    // 소셜 로그인 회원 조회
    Optional<Member> findByProviderAndProviderId(
            String provider, String providerId);

    // 회원 단위 잠금 (크레딧 중복 지급 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Member m WHERE m.memberId = :memberId")
    Optional<Member> findByIdForUpdate(
            @Param("memberId") Long memberId);

}