package com.nabi.service.auth;

import java.io.File;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.nabi.dto.MemberDto;
import com.nabi.dto.MembershipUserDto;
import com.nabi.dto.NotificationDto;
import com.nabi.dto.SchoolDto;
import com.nabi.entity.EmailVerification;
import com.nabi.entity.Member;
import com.nabi.entity.MembershipUser;
import com.nabi.entity.Notification;
import com.nabi.entity.School;
import com.nabi.repository.EmailVerificationRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.MembershipUserRepository;
import com.nabi.repository.NotificationRepository;
import com.nabi.repository.SchoolRepository;
import com.nabi.repository.fcm.FCMRepository;




@Service
public class MemberServiceImpl implements MemberService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private EmailVerificationRepository emailVerificationRepository;
	
	@Autowired
	private BCryptPasswordEncoder bCryptPasswordEncoder;
	
	@Autowired
	private SchoolRepository schoolRepository;
	
    @Autowired
    private JavaMailSender mailSender;
    
	@Value("${pupload}")
	private String pupload;
	
    @Autowired
    private FCMRepository fcmRepository;
    
    @Autowired
    private NotificationRepository notificationRepository;
	
    @Autowired
    private FirebaseMessaging firebaseMessaging;
    

    // 추가
    @Autowired
    private MembershipUserRepository membershipUserRepository;
	
	
	
	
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
		
		//memberRepository.save(memberDto.toEntity());
	      
	      Member member = memberDto.toEntity();
	      
	      if(memberDto.getSchoolId() != null) {
	         School school = schoolRepository.findById(memberDto.getSchoolId())
	               .orElseThrow(() -> new Exception("존재하지 않는 학교"));
	         member.setSchool(school);
	         member.setSchoolLevel(school.getSchoolLevel());
	      }
	      memberRepository.save(member);
	      // ------------------------ 수정함 ---------------------------------------
		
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
		
		try {
			sendVerificationEmail(email, code);
		} catch (Exception e) {
			e.printStackTrace();
			return false;  // 메일 발송에 실패하면 DB 저장없이 바로 false
		}
		
		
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

	@Override
	public List<SchoolDto> searchSchool(String schoolKeyword) throws Exception {
		
		return schoolRepository.findSchoolDtoByNameContaining(schoolKeyword);
	}

	
	
	
	
	// 3. 아이디/비밀번호 찾기 - 똑같이 복분
	@Override
	public boolean findVerifyEmail(String name, String email) throws Exception {
		
		if (memberRepository.findByNameAndEmail(name, email).isEmpty()) {
			throw new Exception("이름과 이메일이 일치하는 회원이 없습니다.");
		}
		
		// 1. 랜덤 6자리 숫자 생성 (100000 ~ 999999)
		String code = String.valueOf((int)(Math.random()*900000) + 100000);
		// 2. 이걸 해시해서 저장용 코드로 만들기
		String codeHash = bCryptPasswordEncoder.encode(code);
		
		
		System.out.println("인증번호: " + code); // 일단 인증번호가 뭔지 알아야하니까...
		
		try {
			sendVerificationEmail(email, code);
		} catch (Exception e) {
			e.printStackTrace();
			return false;  // 메일 발송에 실패하면 DB 저장없이 바로 false
		}
		
		
		EmailVerification emailVerification = new EmailVerification();
		
		emailVerification.setEmail(email);
		emailVerification.setPurpose("find");
		emailVerification.setCodeHash(codeHash);
		emailVerification.setExpiresAt(LocalDateTime.now().plusMinutes(5)); // 5분 후 만료
		
		emailVerificationRepository.save(emailVerification);
		
		return true;
	}

	@Override
	public boolean findCheckEmailCode(String email, String emailCode) throws Exception {
		
		// DB에 있는 해시코드
		EmailVerification emailVerification = emailVerificationRepository.findTopByEmailOrderByCreatedAtDesc(email).orElseThrow(()->new Exception("해당 이메일이 존재하지 않습니다."));
		String codeHash = emailVerification.getCodeHash();
		
		// 비교
		return bCryptPasswordEncoder.matches(emailCode, codeHash);
	}

	@Override
	public MemberDto findId(String name, String email) throws Exception {
		
		Member member = memberRepository.findByNameAndEmail(name, email).orElseThrow(()-> new Exception("이름과 이메일이 일치하는 회원이 없습니다."));
		return member.toDto();
	}
	
	@Override
	public MemberDto findPassword(String name, String email) throws Exception {
		
		Member member = memberRepository.findByNameAndEmail(name, email).orElseThrow(()-> new Exception("이름과 이메일이 일치하는 회원이 없습니다."));
		return member.toDto();
	}

	@Override
	public void changePassword(String loginId, String password) throws Exception {
		
		Member member = memberRepository.findByLoginId(loginId).orElseThrow(()-> new Exception("해당 아이디의 회원이 존재하지 않습니다."));
		member.setPasswordHash(bCryptPasswordEncoder.encode(password));
		memberRepository.save(member);
	}


	
    // 이메일 발송 메서드
    private void sendVerificationEmail(String email, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("[나비] 이메일 인증번호 안내");
        message.setText("인증번호는 [" + code + "] 입니다. 5분 이내에 입력해주세요.");
        mailSender.send(message);
    }

	
	
	
	// 4. FCM 토큰 관련
	//   1) (로그인 하자마자) FCM 토큰 등록 -> 로그인할 때마다 최신 토큰으로 업데이트
	@Override
	public void setFcmToken(Long memberId, String fcmToken) throws Exception {
	
		fcmRepository.updateFcmToken(memberId, fcmToken);
		
	}
	
	//   2) 알림 목록
	@Override
	public List<NotificationDto> fcmNoticeList(Long memberId) throws Exception {
		
		List<Notification> fcmNoticeList = notificationRepository.findByMemberMemberIdAndIsReadFalseOrderByCreatedAtDesc(memberId);
		
		return fcmNoticeList.stream().map(Notification::toDto).collect(Collectors.toList());
	}
	
	@Override
	public List<NotificationDto> fcmNoticeListAll(Long memberId) throws Exception {
		
		List<Notification> fcmNoticeList = notificationRepository.findByMemberMemberIdOrderByCreatedAtDesc(memberId);
		
		return fcmNoticeList.stream().map(Notification::toDto).collect(Collectors.toList());
	}


	
	//   3) 알림 발송 및 DB 저장 (각자 컨트롤러 + 서비스)
	@Override
	public void firebaseSendMessage(NotificationDto notificationDto) throws Exception {
		
		Member member = memberRepository.findById(notificationDto.getMemberId()).orElseThrow(()->new Exception("알림 수신자 오류"));
		String fcmToken = member.getFcmToken();
		if (fcmToken == null || fcmToken.isEmpty()) throw new Exception("fcmToken 없음");
		
		Notification notification = notificationDto.toEntity();
		notificationRepository.save(notification);
		
		com.google.firebase.messaging.Notification noti = com.google.firebase.messaging.Notification.builder()   // 필드명이 겹치니까 구글껀 풀네임으로!
																									.setTitle(notificationDto.getTitle())
																									.setBody(notificationDto.getContent())
																									.build();
		
		Message message = Message.builder()
								 .setToken(fcmToken)
								 .setNotification(noti)
								 //.putData("sendName", notificationDto.getSendName())
								 //.putData("recvName", notificationDto.getRecvName())
								 .putData("notiId", notificationDto.getNotiId() == null ? "" : notificationDto.getNotiId()+"")
								 .build();
		
		try {
			firebaseMessaging.send(message);
		} catch (FirebaseMessagingException e) {
			e.printStackTrace();
		}
		
	}
	
	//   4) 알림 확인
	@Override
	public void fcmNoticeConfirm(Long notiId) throws Exception {
		
		fcmRepository.updateFcmConfirm(notiId);
		
	}
	
	//   5) 미확인 알림 갯수
	@Override
	public Integer fcmNoticeCount(Long memberId) throws Exception {
		
		return notificationRepository.countByMemberMemberIdAndIsReadFalse(memberId);
	}

	
	
	// 5. 회원 탈퇴
	@Override
	public void withdraw(Long memberId, String withdrawReason) throws Exception {
		
		Member member = memberRepository.findById(memberId).orElseThrow(()->new Exception("존재하지 않은 회원입니다."));
		member.setStatus("UNACTIVE");
		member.setWithdrawReason(withdrawReason);
		member.setWithdrawnAt(LocalDateTime.now());
		
		memberRepository.save(member);
	}

	
	
	// 추가
	@Override
	@Transactional(readOnly = true)
	public MembershipUserDto membershipUser(Long memberId) {
	    MembershipUser membershipUser = membershipUserRepository.findByMember_MemberId(memberId);
	    return membershipUser == null ? null : membershipUser.toDto();
	}
}
