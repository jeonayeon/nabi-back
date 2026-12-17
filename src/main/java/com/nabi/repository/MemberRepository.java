package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {
	
	Optional<Member> findByLoginId(String LoginId);
	Optional<Member> findByNameAndEmail(String name, String email);

	
	
	// 소셜로그인에서 DB에 Provider랑 ProviderId로 사용자 정보 찾는 레파지토리
	Optional<Member> findByProviderAndProviderId(String provider, String providerId);

	// 관리자 찾기 - 알림
	List<Member> findByRole(String role);
}
