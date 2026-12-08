package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MockScoreArea;

public interface MockScoreAreaRepository extends JpaRepository<MockScoreArea, Long> {
	// 상세보기
	List<MockScoreArea> findByMock_MockId(Long mockId);
	// 수정 삭제
	Optional<MockScoreArea> findByAreaScoreIdAndMember_MemberId(Long areaScoreId, Long memberId);
	void deleteByMock_MockId(Long mockId);
}
