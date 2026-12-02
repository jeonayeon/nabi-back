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

import com.nabi.dto.JokboPurchaseDto;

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
@Table(name = "jokbo_purchase")
public class JokboPurchase {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "purchase_id", nullable = false)
	private Long purchaseId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "jokbo_id", nullable = false)
	private Jokbo jokbo;

	@Column(name = "use_point", nullable = false)
	private Integer usePoint;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "purchase_at", nullable = false)
	private LocalDateTime purchaseAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (purchaseAt == null) purchaseAt = LocalDateTime.now();
	}

	public JokboPurchaseDto toDto() {
		return JokboPurchaseDto.builder()
				.purchaseId(purchaseId)
				.memberId(member == null ? null : member.getMemberId())
				.jokboId(jokbo == null ? null : jokbo.getJokboId())
				.usePoint(usePoint)
				.purchaseAt(purchaseAt)
				.build();
	}
}
