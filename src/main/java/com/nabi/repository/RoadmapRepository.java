package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Roadmap;

public interface RoadmapRepository extends JpaRepository<Roadmap, Long> {
	
	// 내 로드맵 - 수시/정시별 최신순
	List<Roadmap> findByMember_MemberIdAndTypeOrderByCreatedAtDesc(Long memberId, String type);
	
}
