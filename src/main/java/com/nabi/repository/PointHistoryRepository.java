package com.nabi.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.PointHistory;

public interface PointHistoryRepository
        extends JpaRepository<PointHistory, Long> {

    // 중복 포인트 처리 확인
    Optional<PointHistory> findByEventKey(
            String eventKey);

    // 전체 포인트 내역
    Page<PointHistory> findByMember_MemberIdOrderByPointIdDesc(
            Long memberId,
            Pageable pageable);

    // 적립 또는 사용 내역
    Page<PointHistory> findByMember_MemberIdAndTypeOrderByPointIdDesc(
            Long memberId,
            String type,
            Pageable pageable);

    // 누적 적립 포인트
    @Query("SELECT COALESCE(SUM(p.amount), 0) "
         + "FROM PointHistory p "
         + "WHERE p.member.memberId = :memberId "
         + "AND p.amount > 0")
    Long sumEarnedPoints(
            @Param("memberId") Long memberId);

    // 누적 사용 포인트
    @Query("SELECT COALESCE(SUM(p.amount), 0) "
         + "FROM PointHistory p "
         + "WHERE p.member.memberId = :memberId "
         + "AND p.amount < 0")
    Long sumUsedPoints(
            @Param("memberId") Long memberId);

    // 이번 달 적립 포인트
    @Query("SELECT COALESCE(SUM(p.amount), 0) "
         + "FROM PointHistory p "
         + "WHERE p.member.memberId = :memberId "
         + "AND p.amount > 0 "
         + "AND p.createdAt >= :start "
         + "AND p.createdAt < :end")
    Long sumMonthlyEarnedPoints(
            @Param("memberId") Long memberId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    // 이번 달 사용 포인트
    @Query("SELECT COALESCE(SUM(p.amount), 0) "
         + "FROM PointHistory p "
         + "WHERE p.member.memberId = :memberId "
         + "AND p.amount < 0 "
         + "AND p.createdAt >= :start "
         + "AND p.createdAt < :end")
    Long sumMonthlyUsedPoints(
            @Param("memberId") Long memberId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}