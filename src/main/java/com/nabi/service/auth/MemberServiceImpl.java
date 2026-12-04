package com.nabi.service.auth;

import java.io.File;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;
import com.nabi.entity.EmailVerification;
import com.nabi.repository.EmailVerificationRepository;
import com.nabi.repository.MemberRepository;


@Service
public class MemberServiceImpl implements MemberService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private EmailVerificationRepository emailVerificationRepository;
	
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
		
		// 1. 랜덤 6자리 숫자 생성 (100000 ~ 999999)
		String code = String.valueOf((int)(Math.random()*900000) + 100000);
		// 2. 이걸 해시해서 저장용 코드로 만들기
		String codeHash = bCryptPasswordEncoder.encode(code);
		
		
		System.out.println("인증번호: " + code); // 일단 인증번호가 뭔지 알아야하니까...
		
//		try {
//			sendVerificationEmail(email, code);
//		} catch (Exception e) {
//			e.printStackTrace();
//			return false;  // 메일 발송에 실패하면 DB 저장없이 바로 false
//		}
		
		
		EmailVerification emailVerification = new EmailVerification();
		
		emailVerification.setEmail(email);
		emailVerification.setPurpose("join");
		emailVerification.setCodeHash(codeHash);
		emailVerification.setExpiresAt(LocalDateTime.now().plusMinutes(5)); // 5분 후 만료
		
		emailVerificationRepository.save(emailVerification);
		
		return true;
	}

	@Override
	public boolean checkEmailCode(String email, String emailCode) throws Exception {
		
		// DB에 있는 해시코드
		EmailVerification emailVerification = emailVerificationRepository.findTopByEmailOrderByCreatedAtDesc(email).orElseThrow(()->new Exception("해당 이메일이 존재하지 않습니다."));
		String codeHash = emailVerification.getCodeHash();
		
		// 비교
		return bCryptPasswordEncoder.matches(emailCode, codeHash);
	}

	
	
	
	
	// 3. FCM 토큰 관련
}
