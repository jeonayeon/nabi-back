package com.nabi.controller.auth;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.MemberDto;
import com.nabi.dto.NotificationDto;
import com.nabi.dto.SchoolDto;
import com.nabi.entity.Member;
import com.nabi.service.auth.MemberService;

@RestController
public class MemberController {

	@Autowired
	private MemberService memberService;

	// 1. 회원가입
	@PostMapping("/join")
	public ResponseEntity<Boolean> join(MemberDto memberDto,
			@RequestParam(name = "profile", required = false) MultipartFile profile) {

		try {
			memberService.join(memberDto, profile);
			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/join/doubleId")
	public ResponseEntity<Boolean> doubleId(@RequestParam("id") String id) {

		try {
			return ResponseEntity.ok(memberService.doubleId(id));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 이메일 인증 01. 회원가입용
	@PostMapping("/join/verifyEmail")
	public ResponseEntity<Boolean> verifyEmail(@RequestParam("email") String email) {

		try {
			return ResponseEntity.ok(memberService.verifyEmail(email));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/join/checkEmailCode")
	public ResponseEntity<Boolean> checkEmailCode(@RequestParam("email") String email,
			@RequestParam("emailCode") String emailCode) {

		try {
			return ResponseEntity.ok(memberService.checkEmailCode(email, emailCode));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/join/searchSchool")
	public ResponseEntity<List<SchoolDto>> searchSchool(@RequestParam("schoolKeyword") String schoolKeyword) {

		try {
			return ResponseEntity.ok(memberService.searchSchool(schoolKeyword));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 2. 로그인
	// JwtAuthenticationFilter가 /login 요청을 가로채서 처리 (컨트롤러 불필요)

	// 3. 아이디 찾기 / 비밀번호 찾기

	// 이메일 인증 01. 회원가입용
	@PostMapping("/login/find/verifyEmail")
	public ResponseEntity<Boolean> findVerifyEmail(@RequestParam("name") String name,
			@RequestParam("email") String email) {

		try {
			return ResponseEntity.ok(memberService.findVerifyEmail(name, email));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/login/find/checkEmailCode")
	public ResponseEntity<Boolean> findCheckEmailCode(@RequestParam("email") String email,
			@RequestParam("emailCode") String emailCode) {

		try {
			return ResponseEntity.ok(memberService.findCheckEmailCode(email, emailCode));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/login/findId")
	public ResponseEntity<MemberDto> findId(@RequestParam("name") String name, @RequestParam("email") String email) {

		try {
			return ResponseEntity.ok(memberService.findId(name, email));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/login/findPassword")
	public ResponseEntity<MemberDto> findPassword(@RequestParam("name") String name,
			@RequestParam("email") String email) {

		try {
			return ResponseEntity.ok(memberService.findPassword(name, email));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/login/changePassword")
	public ResponseEntity<Boolean> changePassword(@RequestParam("loginId") String loginId,
			@RequestParam("password") String password) {

		try {
			memberService.changePassword(loginId, password);
			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 4. FCM 토큰 관련
	// 1) (로그인 하자마자) FCM 토큰 등록
	@PostMapping("/member")
	public ResponseEntity<MemberDto> userInfo(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("fcmToken") String fcmToken) {

		try {
			Member member = principalDetails.getMember();
			memberService.setFcmToken(member.getMemberId(), fcmToken);

			return ResponseEntity.ok().build();
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 2) 알림 목록
	@PostMapping("/member/fcmNoticeList")
	public ResponseEntity<List<NotificationDto>> fcmNoticeList (
			@AuthenticationPrincipal PrincipalDetails principalDetails) {

		try {
			Member member = principalDetails.getMember();
			List<NotificationDto> fcmNoticeList = memberService.fcmNoticeList(member.getMemberId());

			return ResponseEntity.ok(fcmNoticeList);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/member/fcmNoticeListAll")
	public ResponseEntity<List<NotificationDto>> fcmNoticeListAll (
			@AuthenticationPrincipal PrincipalDetails principalDetails) {

		try {
			Member member = principalDetails.getMember();
			List<NotificationDto> fcmNoticeList = memberService.fcmNoticeListAll(member.getMemberId());

			return ResponseEntity.ok(fcmNoticeList);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 3) 알림 발송 및 DB 저장 (각자 컨트롤러 + 서비스)

	// 4) 알림 확인
	@PostMapping("/member/fcmNoticeConfirm")
	public ResponseEntity<Boolean> fcmNoticeConfirm(@RequestParam("notiId") Long notiId) {

		try {
			memberService.fcmNoticeConfirm(notiId);

			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 5) 미확인 알림 갯수
	@PostMapping("/member/fcmNoticeCount")
	public ResponseEntity<Integer> fcmNoticeCount(@AuthenticationPrincipal PrincipalDetails principalDetails) {

		try {
			Member member = principalDetails.getMember();

			return ResponseEntity.ok(memberService.fcmNoticeCount(member.getMemberId()));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 6) 알림 모두 읽음 처리 - 종 드롭다운/알림 내역의 "모두 읽음" 버튼이 호출
	@PostMapping("/member/fcmNoticeAllConfirm")
	public ResponseEntity<Boolean> fcmNoticeAllConfirm(@AuthenticationPrincipal PrincipalDetails principalDetails) {

		try {
			Member member = principalDetails.getMember();
			memberService.fcmNoticeAllConfirm(member.getMemberId());

			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 7) 알림 설정 저장 - 마이페이지 알림 설정에서 토글할 때마다 호출
	//    body로 {study:true, payment:false, ...} JSON 받아서 member.notification_settings 컬럼에 저장
	@PutMapping("/member/notificationSettings")
	public ResponseEntity<Boolean> updateNotificationSettings(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Boolean> settings) {

		try {
			Member member = principalDetails.getMember();
			memberService.updateNotificationSettings(member.getMemberId(), settings);

			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 5. 회원 탈퇴
	@PostMapping("/withdraw")
	public ResponseEntity<Void> withdraw(@AuthenticationPrincipal PrincipalDetails principalDetails,
										 @RequestParam(name = "withdrawReason") String withdrawReason) {

		try {
			Member member = principalDetails.getMember();
			memberService.withdraw(member.getMemberId(), withdrawReason);

			return ResponseEntity.ok().body(null);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	
	
	
	
	
	// 헤더 포인트
	@PostMapping("/header/point")
	public ResponseEntity<Long> headerPoint(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		
		try {
			Member member = principalDetails.getMember();
			Long point = member.getPoint();
			
			return ResponseEntity.ok(point);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
		
	}
}
