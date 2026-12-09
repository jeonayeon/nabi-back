package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.ReportDto;

public interface AdminReportService {
	
	List<ReportDto> reportList() throws Exception;
	ReportDto reportDetail(Long reportId) throws Exception;
}
