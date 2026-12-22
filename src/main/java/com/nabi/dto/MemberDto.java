package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.School;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberDto {
	private Long memberId;
	private String email;
	private String emailCode; // 회원가입 이메일 인증번호
	private String loginId;
	private String passwordHash;
	private String name;
	private String nickname;
	private String profileImg;
	private String schoolLevel;
	private Long schoolId;
	private Integer grade;
	private Long point;
	private Boolean statsAgree;
	private String role;
	private String status;
	private String withdrawReason;
	private LocalDateTime withdrawnAt;
	private LocalDateTime lastLoginAt;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private String customerKey;
	private String provider;
	private String providerId;
	private String fcmToken;
	private String notificationSettings;
	private String suspendedReason;
	
	// 추가
	private String schoolName;
	private String membership;

	
	public Member toEntity() {
		return Member.builder()
				.memberId(memberId)
				.email(email)
				.loginId(loginId)
				.passwordHash(passwordHash)
				.name(name)
				.nickname(nickname)
				.profileImg(profileImg)
				.schoolLevel(schoolLevel)
				.school(schoolId == null ? null : School.builder().schoolId(schoolId).build())
				.grade(grade)
				.point(point)
				.statsAgree(statsAgree)
				.role(role)
				.status(status)
				.withdrawReason(withdrawReason)
				.withdrawnAt(withdrawnAt)
				.lastLoginAt(lastLoginAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.customerKey(customerKey)
				.provider(provider)
				.providerId(providerId)
				.fcmToken(fcmToken)
				.notificationSettings(notificationSettings)
				.build();
	}
}
