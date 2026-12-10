package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.dto.MembershipUserDto;
import com.nabi.entity.MembershipUser;
import com.nabi.repository.MembershipUserRepository;

@Service
public class AdminMembershipServiceImpl implements AdminMembershipService {

	@Autowired
	private MembershipUserRepository membershipUserRepository;
	
	
	// 1. 
	@Override
	public List<MembershipUserDto> membershipList() throws Exception {
		
	    List<MembershipUser> membershipList = membershipUserRepository.findAll();

	    return membershipList.stream()
	            .map(MembershipUser::toDto)
	            .collect(Collectors.toList());
	}

}
