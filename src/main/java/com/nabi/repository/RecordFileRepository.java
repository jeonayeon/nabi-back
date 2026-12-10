package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecordFile;

public interface RecordFileRepository extends JpaRepository<RecordFile, Long> {
	// 내가 올린 파일 중 가장 최근 것 하나
	// findFirst                  → 맨 위 한 개만
	// 회원당 파일은 하나지만, 혹시 여러 개 남아 있어도 최신 것만 보여주려고 이렇게 씀
	Optional<RecordFile> findFirstByMember_MemberIdOrderByRecordFileIdDesc(Long memberId);
	
	// 전체 삭제 - 내 파일 정보 전부 지우기
	void deleteByMember_MemberId(Long memberId);
}
