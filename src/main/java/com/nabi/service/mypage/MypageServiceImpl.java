package com.nabi.service.mypage;

import java.io.File;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.InquiryDto;
import com.nabi.dto.NotificationDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.entity.Inquiry;
import com.nabi.entity.Member;
import com.nabi.entity.School;
import com.nabi.repository.InquiryRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.SchoolRepository;
import com.nabi.service.auth.MemberService;
import com.nabi.util.PageInfo;

@Service
@Transactional
public class MypageServiceImpl implements MypageService {
	
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private SchoolRepository schoolRepository;
	@Autowired
	private InquiryRepository inquiryRepository;
	@Autowired
	private MemberService memberService;
	
	@Value("${pupload}")
	private String pupload;
	@Value("${dupload}")
	private String dupload;
	
	// 내 정보 가져오기
	@Override
	public MyPageInfoDto mypageInfo(Long memberId) throws Exception {
		// 1. 회원 찾기
		Member member = memberRepository.findById(memberId)
				.orElseThrow(()->new Exception("회원 정보 없음"));
		// 2. 화면에 보낼 DTO에 옮겨담기
		return member.toMyPageInfoDto();
	}

	// 내 정보 수정
	@Override
	public void modifyMyPageInfo(
			Long memberId, MyPageInfoDto myPageInfoDto,
			MultipartFile pfile, Boolean delImg) throws Exception {

		Member member = memberRepository.findById(memberId)
				.orElseThrow(()->new Exception("회원 정보 없음"));
		member.setGrade(myPageInfoDto.getGrade());
		member.setStatsAgree(myPageInfoDto.getStatsAgree());
		
		// 프로필 사진(새로 골랐을때)
		if(pfile != null && !pfile.isEmpty()) {
			File folder = new File(pupload);
			if(!folder.exists()) {
				folder.mkdirs();
			}
			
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

	// 학교 목록 가져오기
	@Override
	public List<SchoolDto> searchSchool(String keyword) throws Exception {
		return schoolRepository.findTop20ByNameContainingOrderByNameAsc(keyword)
				.stream()
				.map(s -> SchoolDto.builder()
						.schoolId(s.getSchoolId())
						.name(s.getName())
						.schoolLevel(s.getSchoolLevel())
						.schoolType(s.getSchoolType())
						.region(s.getRegion())
						.build())
				.collect(Collectors.toList());
	}

	// 문의 등록
	@Override
	public Long regInquiry(InquiryDto inquiryDto, MultipartFile dfile) throws Exception {
		// 첨부파일 있을때    
		if(dfile != null && !dfile.isEmpty()) {
			File folder = new File(dupload);
		    if (!folder.exists()) {
		        folder.mkdirs();
		    }
			String fileName = inquiryDto.getMemberId() + "_" + System.currentTimeMillis() + "_" + dfile.getOriginalFilename();
			File upFile = new File(dupload, fileName);
			dfile.transferTo(upFile);
			inquiryDto.setFileName(fileName);	
		}
		Inquiry inquiry = inquiryDto.toEntity(); // dto db에 저장하려고 entity로 변환
		inquiryRepository.save(inquiry);
		
		// 문의 알림
		String writer = memberRepository.findById(inquiryDto.getMemberId())
				.map(Member::getName).orElse("학생");
		String body = inquiryDto.getContent() == null ? "" : inquiryDto.getContent();
		if(body.length() > 100) body = body.substring(0, 100) + "...";
		
		for(Member admin : memberRepository.findByRole("ADMIN")) {
			try {
				NotificationDto notiDto = new NotificationDto();
				notiDto.setMemberId(admin.getMemberId());
				notiDto.setTitle("[문의] 새로운 문의 '" + inquiryDto.getTitle() + "' 등록");
				notiDto.setContent(writer + " 학생이 문의를 남겼어요: " + body);
				notiDto.setCategory("ANSWERED");
				notiDto.setSentAt(LocalDateTime.now());
				notiDto.setLinkUrl("/admin/inquiries/detail?inquiryId=" + inquiry.getInquiryId()); // 관리자 족보 검토 화면
				memberService.firebaseSendMessage(notiDto);
			} catch(Exception e) {
				e.printStackTrace();
			}
		}
		
		return inquiry.getInquiryId();
	}

	// 문의 목록 가져오기
	@Override
	public List<InquiryDto> inquiryList(Long memberId, String status, PageInfo pageInfo) throws Exception {
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 10);
		
		Page<Inquiry> page;
		if(status == null || status.equals("전체")) {
			page = inquiryRepository
					.findByMember_MemberIdOrderByCreatedAtDesc(memberId, pageRequest);
		} else {
			page = inquiryRepository
					.findByMember_MemberIdAndStatusOrderByCreatedAtDesc(memberId, status, pageRequest);
		}
		
		Integer allPage = page.getTotalPages();
		Integer startPage = (pageInfo.getCurPage()-1)/10*10+1;
		Integer endPage = Math.min(startPage+9, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		
		return page
				.getContent()
				.stream()
				.map(i -> i.toDto())
				.collect(Collectors.toList());
	}

	@Override
	public InquiryDto inquiryDownload(Long inquiryId, Long memberId) throws Exception {
		Inquiry inquiry = inquiryRepository.findByInquiryIdAndMember_MemberId(inquiryId, memberId)
				.orElseThrow(()->new Exception("문의 없음"));
		if(inquiry.getFileName() == null) throw new Exception("첨부파일 없음");
		return inquiry.toDto();
	}

}
