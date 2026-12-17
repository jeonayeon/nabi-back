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
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nabi.dto.MemberDto;
import com.nabi.dto.mypage.MyPageInfoDto;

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
@Table(name = "member")
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "member_id", nullable = false)
	private Long memberId;

	@Column(name = "email", length = 254, nullable = true)
	private String email;

	@Column(name = "login_id", length = 100)
	private String loginId;

	@Column(name = "password_hash", length = 255)
	private String passwordHash;

	@Column(name = "name", length = 80)
	private String name;

	@Column(name = "nickname", length = 30, nullable = true)
	private String nickname;

	@Column(name = "profile_img", length = 500)
	private String profileImg;

	@Column(name = "school_level", length = 10)
	private String schoolLevel;

	@JsonIgnore
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "school_id")
	private School school;

	@Column(name = "grade", columnDefinition = "TINYINT")
	private Integer grade;

	@ColumnDefault("0")
	@Column(name = "point", nullable = false)
	private Long point;

	@ColumnDefault("false")
	@Column(name = "stats_agree", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean statsAgree;

	@ColumnDefault("'USER'")
	@Column(name = "role", length = 10, nullable = false)
	private String role;

	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "withdraw_reason", columnDefinition = "TEXT")
	private String withdrawReason;

	@Column(name = "withdrawn_at")
	private LocalDateTime withdrawnAt;

	@Column(name = "last_login_at")
	private LocalDateTime lastLoginAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@Column(name = "customer_key", length = 50, unique = true)
	private String customerKey;

	@Column(name = "provider", length = 20)
	private String provider;

	@Column(name = "provider_id", length = 255)
	private String providerId;

	@Column(name = "fcm_token", columnDefinition = "TEXT")
	private String fcmToken;

	@Column(name = "notification_settings", columnDefinition = "JSON")
	private String notificationSettings;
	

	@Column(name = "suspended_reason", length = 500)
	private String suspendedReason;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (point == null) point = 0L;
		if (statsAgree == null) statsAgree = false;
		if (role == null) role = "USER";
		if (status == null) status = "ACTIVE";
	}

	public MemberDto toDto() {
		return MemberDto.builder()
				.memberId(memberId)
				.email(email)
				.loginId(loginId)
				.passwordHash(passwordHash)
				.name(name)
				.nickname(nickname)
				.profileImg(profileImg)
				.schoolLevel(schoolLevel)
				.schoolId(school == null ? null : school.getSchoolId())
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
				.schoolName(school == null ? null : school.getName())
				.suspendedReason(suspendedReason)
				.build();
	}
	
	
	public MyPageInfoDto toMyPageInfoDto() {
		return MyPageInfoDto.builder()
				.nickname(nickname)
				.name(name)
				.profileImg(profileImg)
				.schoolLevel(schoolLevel)
				.email(email)
				.schoolId(school == null? null : school.getSchoolId())
				.schoolName(school == null? null : school.getName())
				.grade(grade)
				.provider(provider)
				.statsAgree(statsAgree)
				.build();
	}
}
