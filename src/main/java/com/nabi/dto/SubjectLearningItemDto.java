package com.nabi.dto;

import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubjectLearningItemDto {
	private Long itemId;
	private Long subjectPlanId;
	private String itemType;
	private String name;
	private String scopeText;
	private String lectureDays;
	private Integer sortNo;

	public SubjectLearningItem toEntity() {
		return SubjectLearningItem.builder()
				.itemId(itemId)
				.subjectPlan(subjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(subjectPlanId).build())
				.itemType(itemType)
				.name(name)
				.scopeText(scopeText)
				.lectureDays(lectureDays)
				.sortNo(sortNo)
				.build();
	}
}
