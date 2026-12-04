package com.nabi.service.mypage;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.InquiryDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;

public interface MypageService {
	// 프로필 정보 가져오기
	MyPageInfoDto mypageInfo(Long memberId) throws Exception;
	// 프로필 정보 수정하기
	void modifyMyPageInfo(Long memberId, MyPageInfoDto myPageInfoDto, MultipartFile pfile, Boolean delImg) throws Exception;
	// 학교 검색
	List<SchoolDto> searchSchool(String keyword) throws Exception;
	
	// 문의 등록
	Long regInquiry(InquiryDto inquiryDto, MultipartFile dfile) throws Exception;
}
