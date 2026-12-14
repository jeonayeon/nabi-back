package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.JokboDto;
import com.nabi.entity.Jokbo;
import com.nabi.entity.Member;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.util.PageInfo;



@Service
public class AdminJokboServiceImpl implements AdminJokboService {

	
	@Autowired
	private JokboRepository jokboRepository;
	
	@Autowired
	private MemberRepository memberRepository;
	
	private static final int PAGE_SIZE = 10;
	
	
	
	// 1. 
	@Override
	public List<JokboDto> jokboList(Integer page) throws Exception {
		
		Pageable pageable = PageRequest.of(page-1, PAGE_SIZE, Sort.by("createdAt").descending());
		List<Jokbo> jokboList = jokboRepository.findAll(pageable).getContent();
		
		return jokboList.stream()
						.map(Jokbo::toDto)
						.collect(Collectors.toList());
	}

	@Override
	public PageInfo jokboPageInfo(Integer page) throws Exception {
		
		long totalCount = jokboRepository.count();
		return PageInfo.of(page, PAGE_SIZE, totalCount);
	}


	
	// 2. 
	@Override
	public JokboDto jokboDetail(Long jokboId) throws Exception {
		
		Jokbo jokbo = jokboRepository.findById(jokboId).orElseThrow(()->new Exception("존재하지 않는 족보입니다."));
		return jokbo.toDto();
	}

	
	// 3. 
	@Override
	public Long jokboReject(Long jokboId, String rejectReason) throws Exception {
		
		Jokbo jokbo = jokboRepository.findById(jokboId).orElseThrow(()->new Exception("존재하지 않는 족보입니다."));

		jokbo.setStatus("REJECT");
		jokbo.setRejectReason(rejectReason);
		jokbo.setReviewedAt(LocalDateTime.now());
		jokboRepository.save(jokbo);
		
		return jokbo.getJokboId();
	}

	@Override
	public Long jokboApprove(Long jokboId, Long point) throws Exception {
		
		Jokbo jokbo = jokboRepository.findById(jokboId).orElseThrow(()->new Exception("존재하지 않는 족보입니다."));
		Member member = memberRepository.findById(jokbo.getMember().getMemberId()).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));

		
		jokbo.setStatus("APPROVE");
		jokbo.setReviewedAt(LocalDateTime.now());
		member.setPoint(point);
		jokboRepository.save(jokbo);
		memberRepository.save(member);
		
		return jokbo.getJokboId();
	}
	
	
}
