package com.nabi.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.Plan;
import com.nabi.entity.PlanWeekCheck;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanWeekCheckDto {
	private Long checkId;
	private Long planId;
	private LocalDate weekStart;
	private String result;
	private String proposals;
	private String status;
	private String appliedIds;
	private LocalDateTime appliedAt;
	private LocalDateTime createdAt;

	public PlanWeekCheck toEntity() {
		return PlanWeekCheck.builder()
				.checkId(checkId)
				.plan(planId == null ? null : Plan.builder().planId(planId).build())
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
