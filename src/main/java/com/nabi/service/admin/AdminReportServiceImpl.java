package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.NotificationDto;
import com.nabi.dto.ReportDto;
import com.nabi.entity.Report;
import com.nabi.repository.ReportRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.util.PageInfo;



@Service
public class AdminReportServiceImpl implements AdminReportService {

	@Autowired
	private ReportRepository reportRepository;
	
	@Autowired
	private MemberService memberService;
	
	private static final int PAGE_SIZE = 10;
	
	
	
	// 1. 
	@Override
	public List<ReportDto> reportList(int page) throws Exception {
	    
		Pageable pageable = PageRequest.of(page - 1, PAGE_SIZE, Sort.by("createdAt").descending());
		
		List<Report> reportList = reportRepository.findAll(pageable).getContent();
		
		return reportList.stream()
						 .map(Report::toDto)
						 .collect(Collectors.toList());
	}
	
	@Override
	public PageInfo reportPageInfo(int page) throws Exception {
	    
		long totalCount = reportRepository.count();
	    return PageInfo.of(page, PAGE_SIZE, totalCount);
	}


	// 2. 
	@Override
	public ReportDto reportDetail(Long reportId) throws Exception {
		
		Report report = reportRepository.findById(reportId).orElseThrow(()->new Exception("존재하지 않는 신고건입니다."));
		
		return report.toDto();
	}

	// 3. 
	@Override
	public Long reportAnswer(Long reportId, String answer) throws Exception {
		
		Report report = reportRepository.findById(reportId).orElseThrow(()->new Exception("존재하지 않는 신고건입니다."));
		
		report.setAnswer(answer);
		report.setAnsweredAt(LocalDateTime.now());
		report.setStatus("DONE");
		reportRepository.save(report);
		
		// 알림 전송 — 실패해도 "처리 완료" 자체는 성공으로 처리해야 하므로 try-catch 로 감쌈
		// (수신자 fcmToken 이 없으면 firebaseSendMessage 가 Exception 던지는데, 그게 전파되면 메인 로직까지 400 처리됨)
		try {
			NotificationDto notiDto = new NotificationDto();
			notiDto.setMemberId(report.getMember().getMemberId());
			notiDto.setTitle("오류 신고 처리 완료");
			notiDto.setContent("신고하신 오류가 처리되었습니다.");
			notiDto.setCategory("REPORT");
			notiDto.setSentAt(LocalDateTime.now());
			notiDto.setLinkUrl("/mypage/report?reportId=" + report.getReportId());
			memberService.firebaseSendMessage(notiDto);
		} catch (Exception e) {
			e.printStackTrace();   // 알림만 실패 — 로그만 남기고 계속 진행
		}

		return report.getReportId();
	}

}
