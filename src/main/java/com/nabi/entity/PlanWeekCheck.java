package com.nabi.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.PlanWeekCheckDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "plan_week_check")
public class PlanWeekCheck {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "check_id", nullable = false)
	private Long checkId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "plan_id", nullable = false)
	private Plan plan;

	@Column(name = "week_start", nullable = false)
	private LocalDate weekStart;

	@Column(name = "result", columnDefinition = "JSON")
	private String result;

	@Column(name = "proposals", columnDefinition = "JSON")
	private String proposals;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "applied_ids", columnDefinition = "JSON")
	private String appliedIds;

	@Column(name = "applied_at")
	private LocalDateTime appliedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "PENDING";
	}

	public PlanWeekCheckDto toDto() {
		return PlanWeekCheckDto.builder()
				.checkId(checkId)
				.planId(plan == null ? null : plan.getPlanId())
				.weekStart(weekStart)
				.result(result)
				.proposals(proposals)
				.status(status)
				.appliedIds(appliedIds)
				.appliedAt(appliedAt)
				.createdAt(createdAt)
				.build();
	}
}
