package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.School;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchoolDto {
	private Long schoolId;
	private String name;
	private String schoolLevel;
	private String schoolType;
	private String region;
	private String district;
	private String address;
	private String status;
	private LocalDateTime updatedAt;
	private String schoolCode;
	private String officeCode;

	public School toEntity() {
		return School.builder()
				.schoolId(schoolId)
				.name(name)
				.schoolLevel(schoolLevel)
				.schoolType(schoolType)
				.region(region)
				.district(district)
				.address(address)
				.status(status)
				.updatedAt(updatedAt)
				.schoolCode(schoolCode)
				.officeCode(officeCode)
				.build();
	}
}
