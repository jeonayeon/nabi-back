package com.nabi.dto.mypage;

import com.nabi.entity.School;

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
	private School schoolName;
	private Integer grade;
	
	public MyPageInfoDto toMyPageInfoDto() {
		return MyPageInfoDto.builder()
				.nickname(nickname)
				.name(name)
				.profileImg(profileImg)
				.schoolLevel(schoolLevel)
				.email(email)
				.schoolId(school == null? null : school.get)
				.schoolName(schoolName)
				.grade(grade)
				.build();
	}
}
