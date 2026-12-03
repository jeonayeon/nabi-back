package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {
	
	Optional<Member> findByLoginId(String LoginId);

}
