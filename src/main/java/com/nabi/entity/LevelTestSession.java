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

import com.nabi.dto.LevelTestSessionDto;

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
@Table(name = "level_test_session")
public class LevelTestSession {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "session_id", nullable = false)
	private Long sessionId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "grade_level", nullable = false, columnDefinition = "TINYINT")
	private Integer gradeLevel;

	@Column(name = "scope_json", columnDefinition = "JSON")
	private String scopeJson;

	@Column(name = "subjects_json", nullable = false, columnDefinition = "JSON")
	private String subjectsJson;

	@ColumnDefault("'IN_PROGRESS'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "time_limit_minutes")
	private Integer timeLimitMinutes;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "started_at", nullable = false)
	private LocalDateTime startedAt;

	@Column(name = "submitted_at")
	private LocalDateTime submittedAt;

	@Column(name = "completed_at")
	private LocalDateTime completedAt;

	@Column(name = "score", nullable = false, columnDefinition = "JSON")
	private String score;

	@Column(name = "weak_units", columnDefinition = "JSON")
	private String weakUnits;

	@Column(name = "analysis", columnDefinition = "TEXT")
	private String analysis;

	@Column(name = "analyzed_at")
	private LocalDateTime analyzedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;
	
	// 남은 시험 시간(초)
	@Column(
	    name = "remaining_seconds",
	    columnDefinition = "INT UNSIGNED"
	)
	private Integer remainingSeconds;

	// 타이머 시작 및 재시작 시각
	@Column(
	    name = "timer_started_at",
	    columnDefinition = "DATETIME(6)"
	)
	private LocalDateTime timerStartedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "IN_PROGRESS";
		if (startedAt == null) startedAt = LocalDateTime.now();
	}

	public LevelTestSessionDto toDto() {
		return LevelTestSessionDto.builder()
				.sessionId(sessionId)
				.memberId(member == null ? null : member.getMemberId())
				.gradeLevel(gradeLevel)
				.scopeJson(scopeJson)
				.subjectsJson(subjectsJson)
				.status(status)
				.timeLimitMinutes(timeLimitMinutes)
				.startedAt(startedAt)
				.submittedAt(submittedAt)
				.completedAt(completedAt)
				.score(score)
				.weakUnits(weakUnits)
				.analysis(analysis)
				.analyzedAt(analyzedAt)
				.createdAt(createdAt)
				.build();
	}
}
