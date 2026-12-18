package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MembershipUser;

public interface MembershipUserRepository extends JpaRepository<MembershipUser, Long> {

    // 회원별 이용권 목록 조회 (최신 등록 순)
    List<MembershipUser> findByMember_MemberIdOrderByMembershipUserIdDesc(
            Long memberId);

}