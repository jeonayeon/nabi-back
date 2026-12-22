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

	// 탈퇴하지 않은 회원만 아이디로 조회
	@Query("SELECT m FROM Member m "
	        + "WHERE m.loginId = :loginId "
	        + "AND m.withdrawnAt IS NULL")
	Optional<Member> findByLoginId(@Param("loginId") String loginId);

    // 관리자 찾기 - 알림
    List<Member> findByRole(String role);

    // 탈퇴하지 않은 회원만 이름과 이메일로 조회
    @Query("SELECT m FROM Member m "
            + "WHERE m.name = :name "
            + "AND LOWER(TRIM(m.email)) = LOWER(TRIM(:email)) "
            + "AND m.withdrawnAt IS NULL")
    Optional<Member> findByNameAndEmail(
            @Param("name") String name,
            @Param("email") String email);


    // 이메일로 회원 조회 (소셜 계정 연동용)
    Optional<Member> findByEmail(String email);

    // 소셜 로그인 회원 조회

    // 탈퇴하지 않은 소셜 회원만 조회
    @Query("SELECT m FROM Member m "
            + "WHERE m.provider = :provider "
            + "AND m.providerId = :providerId "
            + "AND m.withdrawnAt IS NULL")
    Optional<Member> findByProviderAndProviderId(
            @Param("provider") String provider,
            @Param("providerId") String providerId);

    // 회원 단위 잠금 (크레딧 중복 지급 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Member m WHERE m.memberId = :memberId")
    Optional<Member> findByIdForUpdate(
            @Param("memberId") Long memberId);

    // 미탈퇴 회원 아이디 중복 확인
    boolean existsByLoginIdAndWithdrawnAtIsNull(String loginId);

    // 미탈퇴 회원 이메일 중복 확인
    @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END "
            + "FROM Member m "
            + "WHERE LOWER(TRIM(m.email)) = :email "
            + "AND m.withdrawnAt IS NULL")
    boolean existsCurrentEmail(@Param("email") String email);

    // 미탈퇴 회원 로그인 조회
    Optional<Member> findByLoginIdAndWithdrawnAtIsNull(
            String loginId);

    // 미탈퇴 소셜 회원 조회
    Optional<Member> findByProviderAndProviderIdAndWithdrawnAtIsNull(
            String provider, String providerId);
}