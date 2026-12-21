package com.nabi.service.auth;

import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;
import com.nabi.dto.MembershipUserDto;
import com.nabi.dto.NotificationDto;
import com.nabi.dto.SchoolDto;

public interface MemberService {
	
	// 1. 회원가입 
	void join(MemberDto memberDto, MultipartFile profile) throws Exception;
	boolean doubleId(String id) throws Exception;
	boolean verifyEmail(String email) throws Exception;
	boolean checkEmailCode(String email, String emailCode) throws Exception;
	List<SchoolDto> searchSchool(String schoolKeyword) throws Exception;
	
	// 3. 아이디/비밀번호 찾기
	boolean findVerifyEmail(String name, String email) throws Exception;
	boolean findCheckEmailCode(String email, String emailCode) throws Exception;
	MemberDto findId(String name, String email) throws Exception;
	MemberDto findPassword(String name, String email) throws Exception;
	void changePassword(String loginId, String password) throws Exception;
	
	// 4. FCM 토큰 관련
	void setFcmToken(Long memberId, String fcmToken) throws Exception;
	List<NotificationDto> fcmNoticeList(Long memberId) throws Exception;
	List<NotificationDto> fcmNoticeListAll(Long memberId) throws Exception;
    void firebaseSendMessage(NotificationDto notificationDto) throws Exception;
	void fcmNoticeConfirm(Long notiId) throws Exception;
	Integer fcmNoticeCount(Long memberId) throws Exception;
	void fcmNoticeAllConfirm(Long memberId) throws Exception;                       // 모두 읽음
	void updateNotificationSettings(Long memberId, Map<String, Boolean> settings) throws Exception;  // 알림 설정 저장

	// 5. 회원 탈퇴
	void withdraw(Long memberId, String withdrawReason) throws Exception;
	
	
	// 추가
	MembershipUserDto membershipUser(Long memberId);
}
