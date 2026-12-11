package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.ReportDto;
import com.nabi.util.PageInfo;

public interface AdminReportService {
	
	List<ReportDto> reportList(int page) throws Exception;
	PageInfo reportPageInfo(int page) throws Exception;
	ReportDto reportDetail(Long reportId) throws Exception;
}
