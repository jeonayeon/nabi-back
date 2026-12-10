package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.MemberDto;
import com.nabi.util.PageInfo;



public interface AdminMemberService {

	List<MemberDto> memberList(String keyword, String schoolLevel, String membership, String status, PageInfo pageInfo) throws Exception;
}
