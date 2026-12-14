package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.MembershipUserDto;
import com.nabi.util.PageInfo;

public interface AdminMembershipService {
	
	List<MembershipUserDto> membershipList(int page) throws Exception;
	PageInfo membershipPageInfo(int page) throws Exception;
}
