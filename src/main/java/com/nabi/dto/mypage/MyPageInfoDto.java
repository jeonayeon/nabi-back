package com.nabi.dto.mypage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MyPageInfoDto {
	private String nickname;
	private String name;
	private String profileImg;
	private String schoolLevel;
	private String email;
	private Long schoolId;
	private String schoolName;
	private Integer grade;
	private String provider;
	private Boolean statsAgree;
}
