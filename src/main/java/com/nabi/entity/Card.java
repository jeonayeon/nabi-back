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

import com.nabi.dto.CardDto;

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
@Table(name = "card")
public class Card {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "card_id", nullable = false)
	private Long cardId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "billing_key_encrypted", nullable = false, columnDefinition = "TEXT")
	@com.fasterxml.jackson.annotation.JsonIgnore
    private String billingKeyEncrypted;

    public boolean isTossTest() {
        return billingKeyEncrypted != null && billingKeyEncrypted.startsWith("toss-test:v1:");
    }

	@Column(name = "card_name", length = 50, nullable = false)
	private String cardName;

	@Column(name = "last", nullable = false, columnDefinition = "CHAR(4)")
	private String last;

	@ColumnDefault("false")
	@Column(name = "is_default", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isDefault;

	@Column(name = "default_member_id", insertable = false, updatable = false, columnDefinition = "BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN is_default=1 THEN member_id ELSE NULL END) STORED")
	private Long defaultMemberId;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "deleted_at")
	private LocalDateTime deletedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isDefault == null) isDefault = false;
		if (status == null) status = "ACTIVE";
	}

	public CardDto toDto() {
		return CardDto.builder()
				.cardId(cardId)
				.memberId(member == null ? null : member.getMemberId())
				.billingKeyEncrypted(billingKeyEncrypted)
				.cardName(cardName)
				.last(last)
				.isDefault(isDefault)
				.defaultMemberId(defaultMemberId)
				.createdAt(createdAt)
				.status(status)
				.deletedAt(deletedAt)
				.build();
	}
}
