package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.InquiryDto;
import com.nabi.util.PageInfo;

public interface AdminInquiryService {
	
	// 1. 
	List<InquiryDto> inquiryList(int page) throws Exception;
	PageInfo inquiryPageInfo(int page) throws Exception;
	
	// 2. 
	InquiryDto inquiryDetail(Long inquiryId) throws Exception;

	// 3. 
	Long inquiryAnswer(Long inquiryId, String answer) throws Exception;
	
}
