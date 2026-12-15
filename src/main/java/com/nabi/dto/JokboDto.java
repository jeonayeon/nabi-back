package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Jokbo;
import com.nabi.entity.Member;
import com.nabi.entity.School;
import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JokboDto {
	private Long jokboId;
	private Long schoolId;
	private Long memberId;
	private Integer year;
	private Integer semester;
	private String examType;
	private Integer grade;
	private String subjectCode;
	private String subject;
	private Integer price;
	private LocalDateTime createdAt;
	private Boolean hasAnswer;
	private String status;
	private String rejectReason;
	private Long reviewedBy;
	private LocalDateTime reviewedAt;
	private Integer rewardPoint;
	private String fileName;
	private Boolean hasGrading;
	
	// 추가
	private String uploaderName;
	private String schoolName;

	public Jokbo toEntity() {
		return Jokbo.builder()
				.jokboId(jokboId)
				.school(schoolId == null ? null : School.builder().schoolId(schoolId).build())
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.year(year)
				.semester(semester)
				.examType(examType)
				.grade(grade)
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.subject(subject)
				.price(price)
				.createdAt(createdAt)
				.hasAnswer(hasAnswer)
				.status(status)
				.rejectReason(rejectReason)
				.reviewedBy(reviewedBy == null ? null : Member.builder().memberId(reviewedBy).build())
				.reviewedAt(reviewedAt)
				.rewardPoint(rewardPoint)
				.fileName(fileName)
				.hasGrading(hasGrading)
				.build();
	}
}
