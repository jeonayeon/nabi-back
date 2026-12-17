package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.MemberDto;
import com.nabi.dto.UsageDto;
import com.nabi.util.PageInfo;



public interface AdminMemberService {

	// 1. 
	List<MemberDto> memberList(String keyword, String schoolLevel, String membership, String status, PageInfo pageInfo) throws Exception;

	// 2. 
	MemberDto memberDetail(Long memberId) throws Exception;
	UsageDto usage(Long memberId) throws Exception;
	
	// 3.
	Long memberSuspend(Long memberId, String reason) throws Exception;
	Long memberUnSuspend(Long memberId) throws Exception;
}
