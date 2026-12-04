package com.nabi.service.mypage;

import java.io.File;
import java.util.List;
import java.util.stream.Collectors;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.beans.factory.annotation.Value;

import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.entity.Member;
import com.nabi.entity.School;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.SchoolRepository;

@Service
public class MypageServiceImpl implements MypageService {
	
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private SchoolRepository schoolRepository;
	@Value("${pupload}")
	private String pupload;

	
	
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
		member.setNickname(myPageInfoDto.getNickname());
		member.setGrade(myPageInfoDto.getGrade());
		member.setStatsAgree(myPageInfoDto.getStatsAgree());
		
		// 프로필 사진(새로 골랐을때)
		if(pfile != null && !pfile.isEmpty()) {
			File upFile = new File(pupload, pfile.getOriginalFilename());
			pfile.transferTo(upFile);
			member.setProfileImg(pfile.getOriginalFilename());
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
	
	
}
