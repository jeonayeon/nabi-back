package com.nabi.entity;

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

import com.nabi.dto.SubjectLearningItemDto;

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
@Table(name = "subject_learning_item")
public class SubjectLearningItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "item_id", nullable = false)
	private Long itemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "s_plan_id", nullable = false)
	private SubjectPlan subjectPlan;

	@Column(name = "item_type", length = 20, nullable = false)
	private String itemType;

	@Column(name = "name", length = 200, nullable = false)
	private String name;

	@Column(name = "scope_text", columnDefinition = "TEXT")
	private String scopeText;

	@Column(name = "lecture_days", columnDefinition = "JSON")
	private String lectureDays;

	// 교재 목차 { unitKind, lectureCount, units: [{ name, level, from, to }] }. 직접 적거나 사진에서 읽은 것. 없으면 null
	@Column(name = "toc", columnDefinition = "JSON")
	private String toc;

	@ColumnDefault("0")
	@Column(name = "sort_no", nullable = false)
	private Integer sortNo;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (sortNo == null) sortNo = 0;
	}

	public SubjectLearningItemDto toDto() {
		return SubjectLearningItemDto.builder()
				.itemId(itemId)
				.subjectPlanId(subjectPlan == null ? null : subjectPlan.getSubjectPlanId())
				.itemType(itemType)
				.name(name)
				.scopeText(scopeText)
				.lectureDays(lectureDays)
				.sortNo(sortNo)
				.build();
	}
}
