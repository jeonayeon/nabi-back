package com.nabi.service.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.nabi.dto.MemberDto;
import com.nabi.repository.admin.AdminMemberRepository;
import com.nabi.util.PageInfo;


@Service
public class AdminMemberServiceImpl implements AdminMemberService {

	
	@Autowired
	private AdminMemberRepository adminMemberRepository;
	
	
	// 1. 전체 회원 목록
	@Override
	public List<MemberDto> memberList(String keyword, String schoolLevel, String membership, String status, PageInfo pageInfo) throws Exception {
		
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 10);
		
		Long cnt = adminMemberRepository.findMemberCount(keyword, schoolLevel, membership, status);
		Integer allPage = (int)(Math.ceil(cnt.doubleValue()/pageRequest.getPageSize()));
		Integer startPage = (pageInfo.getCurPage()-1)/10*10+1;
		Integer endPage = Math.min(startPage+10, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		
		
		return adminMemberRepository.findMemberListByPaging(keyword, schoolLevel, membership, status, pageRequest);
	}
	
	
	
	// 2. 각 회원 상세 정보

}
