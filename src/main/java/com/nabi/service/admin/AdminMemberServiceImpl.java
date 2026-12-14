package com.nabi.service.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.nabi.dto.MemberDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.admin.AdminMemberRepository;
import com.nabi.util.PageInfo;


@Service
public class AdminMemberServiceImpl implements AdminMemberService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private AdminMemberRepository adminMemberRepository;
	
	private static final int PAGE_SIZE = 10;
	
	
	// 1. 전체 회원 목록
	@Override
	public List<MemberDto> memberList(String keyword, String schoolLevel, String membership, String status, PageInfo pageInfo) throws Exception {
		
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, PAGE_SIZE);
		
		Long cnt = adminMemberRepository.findMemberCount(keyword, schoolLevel, membership, status);
		
		PageInfo computed = PageInfo.of(pageInfo.getCurPage(), PAGE_SIZE, cnt);
		pageInfo.setAllPage(computed.getAllPage());
		pageInfo.setStartPage(computed.getStartPage());
		pageInfo.setEndPage(computed.getEndPage());
		pageInfo.setTotalCount(computed.getTotalCount());
		
		return adminMemberRepository.findMemberListByPaging(keyword, schoolLevel, membership, status, pageRequest);
	}

	
	
	// 2. 각 회원 상세 정보
	@Override
	public MemberDto memberDetail(Long memberId) throws Exception {
		
		Member memberDetail = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));
		return memberDetail.toDto();
	}

	
	
	
	// 3. 이용 정지와 정지 해제
	@Override
	public Long memberSuspend(Long memberId) throws Exception {
		
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));
		member.setStatus("SUSPENDED");
		memberRepository.save(member);
		
		return memberId;
	}



	@Override
	public Long memberUnSuspend(Long memberId) throws Exception {
		
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));
		member.setStatus("ACTIVE");
		memberRepository.save(member);
		
		return memberId;
	}
	
}
