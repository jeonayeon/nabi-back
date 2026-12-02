package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Jokbo;
import com.nabi.entity.JokboPurchase;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JokboPurchaseDto {
	private Long purchaseId;
	private Long memberId;
	private Long jokboId;
	private Integer usePoint;
	private LocalDateTime purchaseAt;

	public JokboPurchase toEntity() {
		return JokboPurchase.builder()
				.purchaseId(purchaseId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.jokbo(jokboId == null ? null : Jokbo.builder().jokboId(jokboId).build())
				.usePoint(usePoint)
				.purchaseAt(purchaseAt)
				.build();
	}
}
