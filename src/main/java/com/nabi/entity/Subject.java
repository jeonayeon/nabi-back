package com.nabi.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import com.nabi.dto.SubjectDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "subject")
public class Subject {

	@Id
	@Column(name = "subject_code", length = 30, nullable = false)
	private String subjectCode;

	@Column(name = "name", length = 100, nullable = false)
	private String name;

	public SubjectDto toDto() {
		return SubjectDto.builder()
				.subjectCode(subjectCode)
				.name(name)
				.build();
	}
}
