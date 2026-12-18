package com.nabi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;



@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UsageDto {
	private Long submissionMonth;
	private Long submissionTotal;
	private Long planMonth;
	private Long planTotal;
	private Long consultMonth;
	private Long consultTotal;
	private Long jokboMonth;
	private Long jokboTotal;

}
