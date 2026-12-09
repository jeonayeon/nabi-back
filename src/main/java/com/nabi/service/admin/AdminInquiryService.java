package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.InquiryDto;

public interface AdminInquiryService {
	
	List<InquiryDto> inquiryList() throws Exception;
	InquiryDto inquiryDetail(Long inquiryId) throws Exception;

}
