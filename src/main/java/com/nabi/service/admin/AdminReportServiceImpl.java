package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.dto.ReportDto;
import com.nabi.entity.Report;
import com.nabi.repository.ReportRepository;



@Service
public class AdminReportServiceImpl implements AdminReportService {

	@Autowired
	private ReportRepository reportRepository;
	
	// 1. 
	@Override
	public List<ReportDto> reportList() throws Exception {
		
		List<Report> reportList = reportRepository.findAll();
		
		return reportList.stream()
						 .map(Report::toDto)
						 .collect(Collectors.toList());
	}

	// 2. 
	@Override
	public ReportDto reportDetail(Long reportId) throws Exception {
		
		Report report = reportRepository.findById(reportId).orElseThrow(()->new Exception("존재하지 않는 신고건입니다."));
		
		return report.toDto();
	}

}
