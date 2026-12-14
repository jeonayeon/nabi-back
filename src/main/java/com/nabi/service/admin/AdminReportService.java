package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.ReportDto;
import com.nabi.util.PageInfo;

public interface AdminReportService {
	
	// 1. 
	List<ReportDto> reportList(int page) throws Exception;
	PageInfo reportPageInfo(int page) throws Exception;
	
	// 2. 
	ReportDto reportDetail(Long reportId) throws Exception;
	
	// 3. 
	Long reportAnswer(Long reportId, String answer) throws Exception;
}
