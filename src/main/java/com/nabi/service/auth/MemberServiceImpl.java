package com.nabi.service.auth;

import java.io.File;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;
import com.nabi.repository.MemberRepository;



public class MemberServiceImpl implements MemberService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private BCryptPasswordEncoder bCryptPasswordEncoder;
	
	@Value("${pupload}")
	private String pupload;
	
	
	// 1. 회원가입
	@Override
	public void join(MemberDto memberDto, MultipartFile profile) throws Exception {
		
		if (memberRepository.findByLoginId(memberDto.getLoginId()).isPresent()) throw new Exception("사용자 아이디 중복 오류");

		if (profile != null && !profile.isEmpty()) {
			File upFile = new File(pupload, profile.getOriginalFilename()); // upFile이라는 이름의 새로운 파일을 만들고 프로필 사진의 경로이름을 제목으로??
			profile.transferTo(upFile);  // 프로필 사진을 그대로 복사
			memberDto.setProfileImg(profile.getOriginalFilename());  // memberDto의 profile_img에도 프로필 사진의 경로이름을 저장해주기
		}
		
		// 시큐리티 로그인은 BCrypt로 비교하므로 비밀번호를 암호화해서 저장해야 한다
		memberDto.setPasswordHash(bCryptPasswordEncoder.encode(memberDto.getPasswordHash()));
		
		// 만약 권한에도 기본값 설정이 안되어있다면, .setRoles("USER") 해줘야 함
		
		memberRepository.save(memberDto.toEntity());
	}

	@Override
	public boolean doubleId(String id) throws Exception {
		
		return memberRepository.findByLoginId(id).isPresent();  // true = 이미 존재 = 중복
	}

	@Override
	public boolean verifyEmail(String email) throws Exception {
		// TODO Auto-generated method stub
		return false;
	}

	
	
	
	
	// 3. FCM 토큰 관련
}
