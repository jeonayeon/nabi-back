package com.nabi.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.JokboPurchase;

public interface JokboPurchaseRepository extends JpaRepository<JokboPurchase, Long> {
	// 내가 산 족보 - 최신순
	Page<JokboPurchase>  findByMember_MemberIdOrderByPurchaseAtDesc(Long memberId, Pageable pageable);
	// 족보 샀는지 여부 - 보기, 다운 권한
	boolean existsByMember_MemberIdAndJokbo_JokboId(Long memberId, Long jokboId);
}
