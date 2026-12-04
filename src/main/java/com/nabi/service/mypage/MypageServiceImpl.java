package com.nabi.service.mypage;

import java.io.File;
import java.util.List;
import java.util.stream.Collectors;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.InquiryDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.entity.Inquiry;
import com.nabi.entity.Member;
import com.nabi.entity.School;
import com.nabi.repository.InquiryRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.SchoolRepository;

@Service
public class MypageServiceImpl implements MypageService {
	
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private SchoolRepository schoolRepository;
	@Autowired
	private InquiryRepository inquiryRepository;
	
	@Value("${pupload}")
	private String pupload;
	@Value("${dupload}")
	private String dupload;
	
	
	@Override
	public MyPageInfoDto mypageInfo(Long memberId) throws Exception {
		// 1. 회원 찾기
		Member member = memberRepository.findById(memberId)
				.orElseThrow(()->new Exception("회원 정보 없음"));
		// 2. 화면에 보낼 DTO에 옮겨담기
		return member.toMyPageInfoDto();
	}

	@Override
	@Transactional
	public void modifyMyPageInfo(
			Long memberId, MyPageInfoDto myPageInfoDto,
			MultipartFile pfile, Boolean delImg) throws Exception {

		Member member = memberRepository.findById(memberId)
				.orElseThrow(()->new Exception("회원 정보 없음"));
		member.setGrade(myPageInfoDto.getGrade());
		member.setStatsAgree(myPageInfoDto.getStatsAgree());
		
		// 프로필 사진(새로 골랐을때)
		if(pfile != null && !pfile.isEmpty()) {
			String fileName = memberId + "_" + System.currentTimeMillis() + "_" + pfile.getOriginalFilename();
			File upFile = new File(pupload, fileName);
			pfile.transferTo(upFile);
			member.setProfileImg(fileName);
		} else if (Boolean.TRUE.equals(delImg)) {
			member.setProfileImg(null); // 사진 지우기 → 다음부터 기본 사진
		}
		
		// 학교(번호로 연결)
		if(myPageInfoDto.getSchoolId() != null) { // 학교 번호가 오면
			School school = schoolRepository.findById(myPageInfoDto.getSchoolId())
					.orElseThrow(()->new Exception("학교 정보 없음"));
			member.setSchool(school);
			member.setSchoolLevel(school.getSchoolLevel());
		}
	}

	@Override
	public List<SchoolDto> searchSchool(String keyword) throws Exception {
		return schoolRepository.findTop20ByNameContainingOrderByNameAsc(keyword)
				.stream()
				.map(s -> SchoolDto.builder()
						.schoolId(s.getSchoolId())
						.name(s.getName())
						.schoolLevel(s.getSchoolLevel())
						.region(s.getRegion())
						.build())
				.collect(Collectors.toList());
	}

	// 문의 등록
	@Override
	public Long regInquiry(InquiryDto inquiryDto, MultipartFile dfile) throws Exception {
		// 첨부파일 있을때
		if(dfile != null && !dfile.isEmpty()) {
			String fileName = inquiryDto.getMemberId() + "_" + System.currentTimeMillis() + "_" + dfile.getOriginalFilename();
			File upFile = new File(dupload, fileName);
			dfile.transferTo(new File(dupload, fileName));
			inquiryDto.setFileName(fileName);	
		}
		
		Inquiry inquiry = inquiryDto.toEntity(); // dto db에 저장하려고 entity로 변환
		inquiryRepository.save(inquiry);
		
		return inquiry.getInquiryId();
		
	}
	

}
