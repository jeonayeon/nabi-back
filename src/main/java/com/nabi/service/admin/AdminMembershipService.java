package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.MembershipUserDto;

public interface AdminMembershipService {
	
	List<MembershipUserDto> membershipList() throws Exception;

}
