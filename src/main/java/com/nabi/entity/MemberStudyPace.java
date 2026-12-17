package com.nabi.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 학생이 실제로 걸리는 시간의 배율. 학생 · 과목 · 종류마다 한 줄이고, 줄이 없으면 1.00이다 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "member_study_pace")
public class MemberStudyPace {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "pace_id", nullable = false)
	private Long paceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "subject_code", length = 30, nullable = false)
	private String subjectCode;

	// PROBLEM(문제 풀기) 또는 READ(읽기 · 정리). 인강은 길이가 정해져 있어 배율을 쓰지 않는다
	@Column(name = "pace_kind", length = 20, nullable = false)
	private String paceKind;

	// 예상 시간에 곱하는 값. 0.70 ~ 1.80
	@Column(name = "factor", precision = 3, scale = 2, nullable = false)
	private BigDecimal factor;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;
}
