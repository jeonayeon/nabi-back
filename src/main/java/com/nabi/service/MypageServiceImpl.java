package com.nabi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.google.api.client.util.Value;
import com.nabi.dto.MemberDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;

@Service
public class MypageServiceImpl implements MypageService {
	
	@Autowired
	private MemberRepository memberRepository;
	
	@Value("${pupload}")
	private String pupload;

	@Override
	public MyPageInfoDto mypageInfo(Long memberId) throws Exception {
		// 1. 회원 찾기
		Member member = memberRepository.findById(memberId)
				.orElseThrow(()->new Exception("회원 정보 없음"));
		
		// 2. 화면에 보낼 DTO에 옮겨담기
		return member.toMyPageInfoDto();
	}
	
	
}
