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
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.AdmissionResultDto;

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
@Table(name = "admission_result")
public class AdmissionResult {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "proof_id", nullable = false)
	private Long proofId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "adm_type", length = 20, nullable = false)
	private String admType;

	@Column(name = "result", length = 10, nullable = false)
	private String result;

	@Column(name = "univ_name", length = 100, nullable = false)
	private String univName;

	@Column(name = "major_name", length = 100, nullable = false)
	private String majorName;

	@Column(name = "year", nullable = false, columnDefinition = "SMALLINT")
	private Integer year;

	@Column(name = "susi_grade", precision = 4, scale = 2)
	private BigDecimal susiGrade;

	@Column(name = "jeongsi_grade", precision = 4, scale = 2)
	private BigDecimal jeongsiGrade;

	@Column(name = "capture_file", length = 500, nullable = false)
	private String captureFile;

	@ColumnDefault("'PENDING'")
	@Column(name = "verification_status", length = 20, nullable = false)
	private String verificationStatus;

	@Column(name = "reject_reason", columnDefinition = "TEXT")
	private String rejectReason;

	@ColumnDefault("'WAIT'")
	@Column(name = "coupon_status", length = 20, nullable = false)
	private String couponStatus;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private Member reviewedBy;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (verificationStatus == null) verificationStatus = "PENDING";
		if (couponStatus == null) couponStatus = "WAIT";
	}

	public AdmissionResultDto toDto() {
		return AdmissionResultDto.builder()
				.proofId(proofId)
				.memberId(member == null ? null : member.getMemberId())
				.admType(admType)
				.result(result)
				.univName(univName)
				.majorName(majorName)
				.year(year)
				.susiGrade(susiGrade)
				.jeongsiGrade(jeongsiGrade)
				.captureFile(captureFile)
				.verificationStatus(verificationStatus)
				.rejectReason(rejectReason)
				.couponStatus(couponStatus)
				.reviewedBy(reviewedBy == null ? null : reviewedBy.getMemberId())
				.reviewedAt(reviewedAt)
				.createdAt(createdAt)
				.reviewedBy(reviewedBy == null ? null : reviewedBy.getMemberId())
				.reviewedByName(reviewedBy == null ? null : reviewedBy.getName())
				.build();
	}
}
