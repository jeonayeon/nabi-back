package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// [통계 상세] 추가: 회원 학생부에서 AI가 뽑은 키워드 (회원마다 한 줄)
//   테이블: sql/record_keyword_20261221.sql
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "record_keyword")
public class RecordKeyword {

	@Id
	@Column(name = "member_id", nullable = false)
	private Long memberId;

	// 키워드 목록 - JSON 배열 글자 (예: ["신약 개발","의료 봉사"])
	@Column(name = "keywords", length = 1000, nullable = false)
	private String keywords;

	// 뽑을 때의 학생부 항목 수 - 지금 수와 다르면 다시 뽑음
	@Column(name = "record_count", nullable = false)
	private Integer recordCount;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;
}
