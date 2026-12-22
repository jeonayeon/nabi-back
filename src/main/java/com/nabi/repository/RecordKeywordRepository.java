package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecordKeyword;

// [통계 상세] 추가: 학생부 키워드 (findAllById로 여러 회원 한 번에)
public interface RecordKeywordRepository extends JpaRepository<RecordKeyword, Long> {
}
