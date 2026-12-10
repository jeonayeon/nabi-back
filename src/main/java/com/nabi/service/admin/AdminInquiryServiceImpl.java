package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.dto.InquiryDto;
import com.nabi.entity.Inquiry;
import com.nabi.repository.InquiryRepository;



@Service
public class AdminInquiryServiceImpl implements AdminInquiryService {

	@Autowired
	private InquiryRepository inquiryRepository;
	
	
	// 1. 
	@Override
	public List<InquiryDto> inquiryList() throws Exception {
		
		List<Inquiry> inquiryList = inquiryRepository.findAll();
		
		return inquiryList.stream()
						 .map(Inquiry::toDto)
						 .collect(Collectors.toList());
	}

	// 2. 
	@Override
	public InquiryDto inquiryDetail(Long inquiryId) throws Exception {
		
		Inquiry inquiry = inquiryRepository.findById(inquiryId).orElseThrow(()->new Exception("존재하지 않는 문의건입니다."));
		
		return inquiry.toDto();
	}

}
