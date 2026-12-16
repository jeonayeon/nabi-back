package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.AdmissionResult;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdmissionResultDto {
	private Long proofId;
	private Long memberId;
	private String admType;
	private String result;
	private String univName;
	private String majorName;
	private Integer year;
	private BigDecimal susiGrade;
	private BigDecimal jeongsiGrade;
	private String captureFile;
	private String verificationStatus;
	private String rejectReason;
	private String couponStatus;
	private Long reviewedBy;
	private LocalDateTime reviewedAt;
	private LocalDateTime createdAt;
	
	// 추가
	private String memberName;
	private String reviewedByName;
	
	private Boolean enrolled;
	private String track;
	private String admPeriod;
	
	
	public AdmissionResult toEntity() {
		return AdmissionResult.builder()
				.proofId(proofId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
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
				.reviewedBy(reviewedBy == null ? null : Member.builder().memberId(reviewedBy).build())
				.reviewedAt(reviewedAt)
				.createdAt(createdAt)
				.track(track)
				.admPeriod(admPeriod)
				.enrolled(enrolled)
				.build();
	}
}
