package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.dto.NotificationDto;
import com.nabi.entity.AdmissionResult;
import com.nabi.entity.Member;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.util.PageInfo;


@Service
public class AdminCertServiceImpl implements AdminCertService {

	
	@Autowired
	private AdmissionResultRepository admissionResultRepository;
	
	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private MemberService memberService;
	
	private static final int PAGE_SIZE = 10;
	
	
	
	// 1.
	@Override
	public List<AdmissionResultDto> certList(int page) throws Exception {
		
	    Pageable pageable = PageRequest.of(page - 1, PAGE_SIZE, Sort.by("createdAt").descending());
		List<AdmissionResult> certList = admissionResultRepository.findAll(pageable).getContent();

		return certList.stream()
					   .map(AdmissionResult::toDto)
					   .collect(Collectors.toList());
	}

	@Override
	public PageInfo certPageInfo(int page) throws Exception {

		long totalCount = admissionResultRepository.count();
	    return PageInfo.of(page, PAGE_SIZE, totalCount);
	}

	
	
	// 2. 
	@Override
	public AdmissionResultDto certDetail(Long proofId) throws Exception {
		
		AdmissionResult certDetail = admissionResultRepository.findById(proofId).orElseThrow(()->new Exception("존재하지 않는 합격건입니다."));
		
		return certDetail.toDto();
	}

	
	// 3. 
	@Override
	public Long certApprove(Long proofId) throws Exception {
		
		// SecurityContextHolder에서 현재 로그인한 사용자 ID 가져오기
		String adminId = SecurityContextHolder.getContext().getAuthentication().getName();
		
		Member admin = memberRepository.findByLoginId(adminId).orElseThrow(() -> new Exception("관리자 정보를 찾을 수 없습니다"));
		
		AdmissionResult cert = admissionResultRepository.findById(proofId).orElseThrow(()->new Exception("존재하지 않는 합격건입니다."));
		
		cert.setVerificationStatus("APPROVED");
		cert.setReviewedAt(LocalDateTime.now());
		cert.setCouponStatus("DONE");
		cert.setReviewedBy(admin);
		admissionResultRepository.save(cert);
		
		
		// 알림 전송 — 실패해도 "승인" 자체는 성공으로 처리
		try {
		    NotificationDto notiDto = new NotificationDto();
		    notiDto.setMemberId(cert.getMember().getMemberId());
		    notiDto.setTitle("합격 인증 승인");
		    notiDto.setContent("업로드하신 합격 인증이 승인되었습니다.");
		    notiDto.setCategory("CERT");
		    notiDto.setSentAt(LocalDateTime.now());
		    notiDto.setLinkUrl("/consult/result");
		    memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }

		return cert.getProofId();
	}

	@Override
	public Long certReject(Long proofId, String rejectReason) throws Exception {
		
		// SecurityContextHolder에서 현재 로그인한 사용자 ID 가져오기
		String adminId = SecurityContextHolder.getContext().getAuthentication().getName();
				
		Member admin = memberRepository.findByLoginId(adminId).orElseThrow(() -> new Exception("관리자 정보를 찾을 수 없습니다"));
		
		AdmissionResult cert = admissionResultRepository.findById(proofId).orElseThrow(()->new Exception("존재하지 않는 합격건입니다."));
		
		cert.setVerificationStatus("REJECT");
		cert.setRejectReason(rejectReason);
		cert.setReviewedAt(LocalDateTime.now());
		cert.setReviewedBy(admin);
		admissionResultRepository.save(cert);
		
		
		// 알림 전송 — 실패해도 "반려" 자체는 성공으로 처리
		try {
		    NotificationDto notiDto = new NotificationDto();
		    notiDto.setMemberId(cert.getMember().getMemberId());
		    notiDto.setTitle("합격 인증 반려");
		    notiDto.setContent("업로드하신 합격 인증이 반려되었습니다. 사유: " + rejectReason);
		    notiDto.setCategory("CERT");
		    notiDto.setSentAt(LocalDateTime.now());
		    notiDto.setLinkUrl("/consult/result");
		    memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }

		return cert.getProofId();
	}

	// 검증 상태별 전체 카운트
	@Override
	public long countByVerificationStatus(String status) {
		return admissionResultRepository.countByVerificationStatus(status);
	}

	// 쿠폰 상태별 전체 카운트
	@Override
	public long countByCouponStatus(String status) {
		return admissionResultRepository.countByCouponStatus(status);
	}
}
