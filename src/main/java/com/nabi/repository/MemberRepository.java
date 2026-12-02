package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {

}
