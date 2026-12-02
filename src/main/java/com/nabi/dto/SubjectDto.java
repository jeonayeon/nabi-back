package com.nabi.dto;

import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubjectDto {
	private String subjectCode;
	private String name;

	public Subject toEntity() {
		return Subject.builder()
				.subjectCode(subjectCode)
				.name(name)
				.build();
	}
}
