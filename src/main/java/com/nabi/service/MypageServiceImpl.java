package com.nabi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.google.api.client.util.Value;
import com.nabi.dto.MemberDto;
import com.nabi.repository.MemberRepository;

@Service
public class MypageServiceImpl implements MypageService {
	
	@Autowired
	private MemberRepository memberRepository;
	
	@Value("${pupload}")
	private String pupload;

	@Override
	public MemberDto mypageInfo(Long memberId) throws Exception {
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception())
		return null;
	}
	
	
}
