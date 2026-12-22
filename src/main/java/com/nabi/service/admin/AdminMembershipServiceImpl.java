package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import com.nabi.dto.MembershipUserDto;
import com.nabi.repository.MembershipUserRepository;
import com.nabi.util.PageInfo;

@Service
public class AdminMembershipServiceImpl implements AdminMembershipService {

	@Autowired
	private MembershipUserRepository membershipUserRepository;
	
	private static final int PAGE_SIZE = 10;
	
	// 1. 
	@Override
	@Transactional(readOnly = true)
	public List<MembershipUserDto> membershipList(int page) throws Exception {
	    
		PageRequest pageRequest = PageRequest.of(page - 1, PAGE_SIZE);
	    
		return membershipUserRepository.findAll(pageRequest)
	            .stream()
	            .map(item -> {
                    MembershipUserDto dto = item.toDto();
                    dto.setMembershipType(item.getMembership().getType());
                    dto.setTossTest(item.getCard() != null && item.getCard().isTossTest());
                    return dto;
                })
	            .collect(Collectors.toList());
	}


	@Override
	public PageInfo membershipPageInfo(int page) throws Exception {
		
		long totalCount = membershipUserRepository.count();
		return PageInfo.of(page, PAGE_SIZE, totalCount);
	}

	
}
