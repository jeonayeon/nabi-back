package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.nabi.dto.MemberDto;
import com.nabi.dto.NotificationDto;
import com.nabi.dto.UsageDto;
import com.nabi.entity.Member;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.admin.AdminMemberRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.util.PageInfo;


@Service
public class AdminMemberServiceImpl implements AdminMemberService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private AdminMemberRepository adminMemberRepository;
	
	@Autowired
	private ProblemSubmissionRepository problemSubmissionRepository;
	
	@Autowired
	private PlanRepository planRepository;
	
	@Autowired
	private ConsultRepository consultRepository;
	
	@Autowired
	private JokboRepository jokboRepository;

	@Autowired
	private MemberService memberService;
	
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
	
	@Override
	public UsageDto usage(Long memberId) throws Exception {
		
		LocalDateTime since = LocalDateTime.now().minusMonths(1);
		
		UsageDto usageDto = new UsageDto();

		usageDto.setSubmissionTotal(problemSubmissionRepository.countByMember_MemberId(memberId));
		usageDto.setSubmissionMonth(problemSubmissionRepository.countByMember_MemberIdAndCreatedAtAfter(memberId, since));
		usageDto.setPlanTotal(planRepository.countByMember_MemberId(memberId));
		usageDto.setPlanMonth(planRepository.countByMember_MemberIdAndCreatedAtAfter(memberId, since));
		usageDto.setConsultTotal(consultRepository.countByMember_MemberId(memberId));
		usageDto.setConsultMonth(consultRepository.countByMember_MemberIdAndCreatedAtAfter(memberId, since));
		usageDto.setJokboTotal(jokboRepository.countByMember_MemberId(memberId));
		usageDto.setJokboMonth(jokboRepository.countByMember_MemberIdAndCreatedAtAfter(memberId, since));	
		
		return usageDto;
	}

	
	
	
	// 3. 이용 정지 — 해당 회원에게 알림 전송
	@Override
	public Long memberSuspend(Long memberId, String reason) throws Exception {
		
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));
		member.setStatus("SUSPENDED");
		member.setSuspendedReason(reason);
		memberRepository.save(member);

		// 정지 알림 (FCM 푸시 + DB 저장)
		try {
			NotificationDto notiDto = new NotificationDto();
			notiDto.setMemberId(memberId);
			notiDto.setTitle("이용 정지 안내");
			notiDto.setContent("회원님의 계정이 이용 정지되었습니다. 사유: " + reason);
			notiDto.setCategory("ACCOUNT");
			notiDto.setSentAt(LocalDateTime.now());
			memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }
		
		return memberId;
	}



	@Override
	public Long memberUnSuspend(Long memberId) throws Exception {
		
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않는 회원입니다."));
		member.setStatus("ACTIVE");
		member.setSuspendedReason(null);
		memberRepository.save(member);

		// 정지 해제 알림 (FCM 푸시 + DB 저장)
		try {
			NotificationDto notiDto = new NotificationDto();
			notiDto.setMemberId(memberId);
			notiDto.setTitle("이용 정지 해제 안내");
			notiDto.setContent("회원님의 계정 이용 정지가 해제되었습니다. 정상적으로 서비스를 이용하실 수 있습니다.");
			notiDto.setCategory("ACCOUNT");
			notiDto.setSentAt(LocalDateTime.now());
			memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }
		
		return memberId;
	}

	
}
