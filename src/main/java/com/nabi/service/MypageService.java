package com.nabi.service;

import com.nabi.dto.MemberDto;

public interface MypageService {
	MemberDto mypageInfo(Long memberId) throws Exception;
}
