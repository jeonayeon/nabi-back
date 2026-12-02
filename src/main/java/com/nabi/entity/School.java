package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.SchoolDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "school")
public class School {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "school_id", nullable = false)
	private Long schoolId;

	@Column(name = "name", length = 100, nullable = false)
	private String name;

	@Column(name = "school_level", length = 10, nullable = false)
	private String schoolLevel;

	@Column(name = "school_type", length = 30)
	private String schoolType;

	@Column(name = "region", length = 30)
	private String region;

	@Column(name = "district", length = 50)
	private String district;

	@Column(name = "address", length = 300)
	private String address;

	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@Column(name = "school_code", length = 20)
	private String schoolCode;

	@Column(name = "office_code", length = 20)
	private String officeCode;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "ACTIVE";
	}

	public SchoolDto toDto() {
		return SchoolDto.builder()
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
