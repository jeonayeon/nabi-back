package com.nabi.entity;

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

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.RecordItemDto;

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
@Table(name = "record_item")
public class RecordItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "item_id", nullable = false)
	private Long itemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "record_file_id")
	private RecordFile recordFile;

	@Column(name = "tab", length = 20, nullable = false)
	private String tab;

	@Column(name = "area", length = 100)
	private String area;

	@Column(name = "title", length = 200)
	private String title;

	@Column(name = "grade_period", length = 50)
	private String gradePeriod;

	@Column(name = "origin_text", nullable = false, columnDefinition = "LONGTEXT")
	private String originText;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public RecordItemDto toDto() {
		return RecordItemDto.builder()
				.itemId(itemId)
				.memberId(member == null ? null : member.getMemberId())
				.recordFileId(recordFile == null ? null : recordFile.getRecordFileId())
				.tab(tab)
				.area(area)
				.title(title)
				.gradePeriod(gradePeriod)
				.originText(originText)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
