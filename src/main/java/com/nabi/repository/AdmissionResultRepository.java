package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.AdmissionResult;


public interface AdmissionResultRepository extends JpaRepository<AdmissionResult, Long> {
	// 합격 결과 목록
	List<AdmissionResult> findByMember_MemberIdOrderByCreatedAtDesc(Long memberId);
	// 같은 회원 · 같은 입시 연도에서 등록으로 체크된 결과 - 등록은 한 곳만
	List<AdmissionResult> findByMember_MemberIdAndYearAndEnrolledTrue(Long memberId, Integer year);
	// 승인 + 통계 동의한 회원 + 수시/정시 - 비슷한 성적대 통계용
	List<AdmissionResult> findByVerificationStatusAndAdmPeriodAndMember_StatsAgreeTrue(String verificationStatus, String admPeriod);

	List<AdmissionResult> findTop3ByVerificationStatusOrderByCreatedAtDesc(String status);

	// 전체 건수 카운트 — 검증 상태별
	long countByVerificationStatus(String verificationStatus);

	// 쿠폰 상태별 카운트
	long countByCouponStatus(String couponStatus);
}
