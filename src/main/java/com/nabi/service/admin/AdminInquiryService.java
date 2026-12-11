package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.InquiryDto;
import com.nabi.util.PageInfo;

public interface AdminInquiryService {
	
	List<InquiryDto> inquiryList(int page) throws Exception;
	PageInfo inquiryPageInfo(int page) throws Exception;
	InquiryDto inquiryDetail(Long inquiryId) throws Exception;

	
}
