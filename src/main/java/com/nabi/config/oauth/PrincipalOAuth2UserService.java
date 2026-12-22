package com.nabi.config.oauth;

import java.util.Optional;

import com.nabi.service.credit.CreditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import com.nabi.auth.PrincipalDetails;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.SignupEmailHistoryService;



// 10. PrincipalOAuth2UserService : 소셜 로그인 성공 후 사용자 정보 처리 서비스
 
// 소셜 로그인
// 카카오페이지에서 로그인 성공시, 1. 인가 코드 : 인가 코드는 1회용이라 가로채도 내가 이미 써버리면 무효
//						   2. 엑세스 토큰 : 액세스 토큰 요청은 서버끼리 직접 통신해서 중간에 가로챌 수 없음
//						   3. 사용자 정보 (받고나면 엑세스 토큰도 그냥 버림)
// 사용자 정보까지 받고 나면, 여기에서 우리 DB에 있는 회원인지 확인! 
// 있으면 OAuth2SuccessHandler에서 우리 서비스의 JWT 토큰 발급해서 쿠키에 담아주고, 그 다음부턴 일반 로그인이랑 똑같이 인증하고 다니면 됨ㅇㅇ
// 없으면 자동 회원가입

// 1) OAuth2User1(=loadUser) : 네이버, 카카오에서 받은 사용자 정보 넘기는 역할
// 2) OAuth2User2(=processOAuth2User) : UserInfo 객체 생성 -> DB에서 조회 -> 있으면 저장, 없으면 회원가입 -> PrincipalDetails 객체 생성



@Service
public class PrincipalOAuth2UserService extends DefaultOAuth2UserService {

	@Autowired
    private CreditService creditService;

	@Autowired
	private SignupEmailHistoryService signupEmailHistoryService;
	
    @Autowired
	private MemberRepository memberRepository;
	
	
	
	// Spring이 자동 호출 : 소셜 서버에서 사용자 정보 받아와서 processOAuth2User로 넘김
	@Override
	@org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
		
		OAuth2User oAuth2User = super.loadUser(userRequest);
		return processOAuth2User(userRequest, oAuth2User);
	}

	
	
	private OAuth2User processOAuth2User(OAuth2UserRequest userRequest, OAuth2User oAuth2User) {
		
		// 1. 어느 소셜 서비스인지 판별 → 맞는 UserInfo 객체 생성
		String registrationId = userRequest.getClientRegistration().getRegistrationId();
		OAuth2UserInfo oAuth2UserInfo;
		
		if (registrationId.equals("naver")) {
			oAuth2UserInfo = new NaverUserInfo(oAuth2User.getAttribute("response"));
		} else if(registrationId.equals("kakao")) {
			oAuth2UserInfo = new KakaoUserInfo(oAuth2User.getAttributes());
		} else {
			System.out.println("카카오 네이버만 지원");
			return null;
		}
		System.out.println(oAuth2UserInfo);
		
		
		
		// 2. 미탈퇴 소셜 회원 조회
		Optional<Member> omember =
		        memberRepository.findByProviderAndProviderId(
		                oAuth2UserInfo.getProvider(),
		                oAuth2UserInfo.getProviderId());

		Member member;
		boolean firstSignup = false;

		// 3. 신규 소셜 회원가입
		if (omember.isEmpty()) {

		    String email = oAuth2UserInfo.getEmail();

		    // 이메일이 없는 경우 신규 가입 제한
		    if (email == null || email.isBlank()) {
		        throw new OAuth2AuthenticationException(
		                "email_required");
		    }

		    email = email.trim()
		            .toLowerCase(java.util.Locale.ROOT);

		    // 미탈퇴 회원 이메일 중복 검사
		    if (memberRepository.existsCurrentEmail(email)) {
		        throw new OAuth2AuthenticationException(
		                "email_already_exists");
		    }

		    // 소셜 회원 아이디 중복 검사
		    if (memberRepository.existsByLoginIdAndWithdrawnAtIsNull(
		            oAuth2UserInfo.getProviderId())) {

		        throw new OAuth2AuthenticationException(
		                "login_id_already_exists");
		    }

		    // 소셜 신규 회원의 이메일 가입 이력 확인 및 등록
		    firstSignup =
		            signupEmailHistoryService.claimFirstSignup(email);

		    member = Member.builder()
		            .loginId(oAuth2UserInfo.getProviderId())
		            .email(email)
		            .name(oAuth2UserInfo.getName())
		            .nickname(oAuth2UserInfo.getNickname())
		            .profileImg(oAuth2UserInfo.getProfileImage())
		            .provider(oAuth2UserInfo.getProvider())
		            .providerId(oAuth2UserInfo.getProviderId())
		            .build();

		} else {

		    // 기존 소셜 회원 로그인
		    member = omember.get();

		    if (!"ACTIVE".equals(member.getStatus())
		            || member.getWithdrawnAt() != null) {

		        throw new OAuth2AuthenticationException(
		                "inactive_member");
		    }

		    member.setName(oAuth2UserInfo.getName());
		    member.setNickname(oAuth2UserInfo.getNickname());
		    member.setProfileImg(oAuth2UserInfo.getProfileImage());

		    // 기존 이메일은 자동 변경하지 않음
		}

		memberRepository.save(member);

		// 신규 회원만 무료 크레딧 지갑 생성
		if (omember.isEmpty()) {
		    creditService.grantSignupCredit(
		            member.getMemberId(), firstSignup);
		}

		// 4. 인증 회원 정보 반환
		return new PrincipalDetails(
		        member, oAuth2User.getAttributes());
	
	}
				
}
