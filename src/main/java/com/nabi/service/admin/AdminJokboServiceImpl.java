package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.JokboDto;
import com.nabi.dto.NotificationDto;
import com.nabi.entity.Jokbo;
import com.nabi.entity.Member;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.service.jokbo.JokboApprovedEvent;
import com.nabi.util.PageInfo;



@Service
public class AdminJokboServiceImpl implements AdminJokboService {

	
	@Autowired
	private JokboRepository jokboRepository;
	
	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private MemberService memberService;
	
	private static final int PAGE_SIZE = 10;
	
	@Autowired
	private ApplicationEventPublisher eventPublisher; // 승인 신호 보내기용	
	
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

		jokbo.setStatus("REJECTED");
		jokbo.setRejectReason(rejectReason);
		jokbo.setReviewedAt(LocalDateTime.now());
		jokboRepository.save(jokbo);
		
		// 알림 전송 — 실패해도 "반려" 자체는 성공으로 처리 (fcmToken 없을 때 메인 로직 500 방지)
		try {
		    NotificationDto notiDto = new NotificationDto();
		    notiDto.setMemberId(jokbo.getMember().getMemberId());
		    notiDto.setTitle("족보 승인 반려");
		    notiDto.setContent("업로드하신 족보가 반려되었습니다. 사유: " + rejectReason);
		    notiDto.setCategory("JOKBO");
		    notiDto.setSentAt(LocalDateTime.now());
		    notiDto.setLinkUrl("/jokbo?tab=mine");
		    memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }

		return jokbo.getJokboId();
	}

	@Override
	public Long jokboApprove(Long jokboId, Long point) throws Exception {
		
		Jokbo jokbo = jokboRepository.findById(jokboId).orElseThrow(()->new Exception("존재하지 않는 족보입니다."));
		Member member = memberRepository.findById(jokbo.getMember().getMemberId()).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));

		
		jokbo.setStatus("APPROVED");
		jokbo.setRewardPoint(point.intValue());
		jokbo.setStatus("APPROVED");		
		jokbo.setReviewedAt(LocalDateTime.now());
		member.setPoint(member.getPoint() + point); // 기존 포인트에 더하기 (setPoint(point)만 쓰면 덮어써짐)
		jokboRepository.save(jokbo);
		memberRepository.save(member);
		
		// 승인 신호 → JokboAutoAnalyzer가 커밋 뒤 바로 분석
		eventPublisher.publishEvent(new JokboApprovedEvent(jokbo.getJokboId()));
		
		// 알림 전송 — 실패해도 "승인" 자체는 성공으로 처리
		try {
		    NotificationDto notiDto = new NotificationDto();
		    notiDto.setMemberId(jokbo.getMember().getMemberId());
		    notiDto.setTitle("족보 승인 완료");
		    notiDto.setContent("업로드하신 족보가 승인되었습니다.");
		    notiDto.setCategory("JOKBO");
		    notiDto.setSentAt(LocalDateTime.now());
		    notiDto.setLinkUrl("/jokbo?tab=mine");
		    memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }

		return jokbo.getJokboId();
	}
	
	
}
