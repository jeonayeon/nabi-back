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

	// 4. 첨부파일 다운로드 (관리자용 — 소유자 체크 없음, 팀원의 /mypage 쪽과 별도)
	InquiryDto inquiryDownload(Long inquiryId) throws Exception;

}
