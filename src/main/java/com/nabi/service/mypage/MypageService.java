package com.nabi.service.mypage;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.InquiryDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.util.PageInfo;

public interface MypageService {
	// 프로필 정보 가져오기
	MyPageInfoDto mypageInfo(Long memberId) throws Exception;
	// 프로필 정보 수정하기
	void modifyMyPageInfo(Long memberId, MyPageInfoDto myPageInfoDto, MultipartFile pfile, Boolean delImg) throws Exception;
	// 학교 검색
	List<SchoolDto> searchSchool(String keyword) throws Exception;
	
	// 문의 등록
	Long regInquiry(InquiryDto inquiryDto, MultipartFile dfile) throws Exception;
	// 문의 목록 가져오기
	List<InquiryDto> inquiryList(Long memberId, String status, PageInfo pageInfo) throws Exception;
	// 문의 상세 보기
	InquiryDto inquiryDownload(Long inquiryId, Long memberId) throws Exception;
}
