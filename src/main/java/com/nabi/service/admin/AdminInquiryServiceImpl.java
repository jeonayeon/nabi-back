package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.InquiryDto;
import com.nabi.dto.NotificationDto;
import com.nabi.entity.Inquiry;
import com.nabi.repository.InquiryRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.util.PageInfo;





@Service
public class AdminInquiryServiceImpl implements AdminInquiryService {

	@Autowired
	private InquiryRepository inquiryRepository;
	
	@Autowired
	private MemberService memberService;
	
	private static final int PAGE_SIZE = 10;
	
	
	// 1. 
	@Override
	public List<InquiryDto> inquiryList(int page) throws Exception {
		
	    Pageable pageable = PageRequest.of(page - 1, PAGE_SIZE, Sort.by("createdAt").descending());
	    List<Inquiry> inquiryList = inquiryRepository.findAll(pageable).getContent();
	    
		return inquiryList.stream()
						 .map(Inquiry::toDto)
						 .collect(Collectors.toList());
	}
	
	@Override
	public PageInfo inquiryPageInfo(int page) throws Exception {
	    
		long totalCount = inquiryRepository.count();
	    return PageInfo.of(page, PAGE_SIZE, totalCount);
	}

	
	// 2. 
	@Override
	public InquiryDto inquiryDetail(Long inquiryId) throws Exception {
		
		Inquiry inquiry = inquiryRepository.findById(inquiryId).orElseThrow(()->new Exception("존재하지 않는 문의건입니다."));
		
		return inquiry.toDto();
	}

	
	// 3. 
	@Override
	public Long inquiryAnswer(Long inquiryId, String answer) throws Exception {
		
		Inquiry inquiry = inquiryRepository.findById(inquiryId).orElseThrow(()->new Exception("존재하지 않는 문의건입니다."));
		inquiry.setAnswer(answer);
		inquiry.setStatus("COMPLETED");
		inquiry.setAnsweredAt(LocalDateTime.now());
		inquiryRepository.save(inquiry);
		
		// 알림 전송 — 실패해도 "답변 저장"은 성공으로 처리 (fcmToken 없을 때 메인 로직 500 방지)
		try {
			NotificationDto notiDto = new NotificationDto();
			notiDto.setMemberId(inquiry.getMember().getMemberId());
			notiDto.setTitle("문의 답변 완료");
			notiDto.setContent("문의하신 내용에 답변이 등록되었습니다.");
			notiDto.setCategory("ANSWERED");
			notiDto.setSentAt(LocalDateTime.now());
			notiDto.setLinkUrl("/mypage/inquiry?inquiryId=" + inquiry.getInquiryId());
			memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) { e.printStackTrace(); }

		return inquiry.getInquiryId();
	}

	// 4. 관리자용 첨부파일 조회
	//    팀원의 /mypage/inquiry/download 와 달리 memberId 체크 없이 inquiryId 로만 조회
	//    (관리자는 누가 쓴 문의든 파일 열람 가능해야 하므로)
	@Override
	public InquiryDto inquiryDownload(Long inquiryId) throws Exception {

		Inquiry inquiry = inquiryRepository.findById(inquiryId)
				.orElseThrow(() -> new Exception("존재하지 않는 문의건입니다."));

		return inquiry.toDto();
	}

}
