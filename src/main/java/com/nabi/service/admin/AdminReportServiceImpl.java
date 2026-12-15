package com.nabi.service.admin;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.nabi.dto.ReportDto;
import com.nabi.entity.Report;
import com.nabi.repository.ReportRepository;
import com.nabi.util.PageInfo;



@Service
public class AdminReportServiceImpl implements AdminReportService {

	@Autowired
	private ReportRepository reportRepository;
	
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
		
		return report.getReportId();
	}

}
