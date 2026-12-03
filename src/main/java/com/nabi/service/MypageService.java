package com.nabi.service;

import com.nabi.dto.MemberDto;
import com.nabi.dto.mypage.MyPageInfoDto;

public interface MypageService {
	MyPageInfoDto mypageInfo(Long memberId) throws Exception;
}
