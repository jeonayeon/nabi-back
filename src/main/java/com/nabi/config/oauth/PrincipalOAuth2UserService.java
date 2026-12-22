package com.nabi.config.oauth;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import com.nabi.auth.PrincipalDetails;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;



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
	private MemberRepository memberRepository;
	
	
	
	// Spring이 자동 호출 : 소셜 서버에서 사용자 정보 받아와서 processOAuth2User로 넘김
	@Override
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
		
		
		
		// 2. DB에서 기존 회원 조회 (provider + providerId 조합으로 구분)
		Optional<Member> omember = memberRepository.findByProviderAndProviderId(oAuth2UserInfo.getProvider(), oAuth2UserInfo.getProviderId());



		// 3. 회원 판별 로직
		Member member;

		if (omember.isPresent()) {
			// ── 케이스 A: 이미 소셜 연동된 회원 → 최신 정보 업데이트만
			member = omember.get();
			member.setName(oAuth2UserInfo.getName());
			member.setNickname(oAuth2UserInfo.getNickname());
			member.setEmail(oAuth2UserInfo.getEmail());
			member.setProfileImg(oAuth2UserInfo.getProfileImage());

		} else {
			// provider+providerId로 못 찾음 → 이메일로 기존 일반회원 조회 시도
			// ※ 이메일 기반 연동: 네이버는 이메일을 제공하므로 가능, 카카오는 getEmail()이 null이라 불가
			//   → 카카오도 연동하려면 카카오 비즈앱 등록 후 KakaoUserInfo.getEmail()에서 이메일 파싱 필요
			String socialEmail = oAuth2UserInfo.getEmail();
			Optional<Member> emailMember = Optional.empty();

			if (socialEmail != null && !socialEmail.isEmpty()) {
				emailMember = memberRepository.findByEmail(socialEmail);
			}

			if (emailMember.isPresent()) {
				// ── 케이스 B: 같은 이메일의 일반회원 존재 → 소셜 정보 연동 (계정 합치기)
				// 기존 일반회원 계정에 provider/providerId를 붙여서 다음부터 소셜로도 로그인 가능하게 함
				// loginId, password 등 기존 정보는 그대로 유지 → 일반 로그인도 여전히 가능
				member = emailMember.get();
				member.setProvider(oAuth2UserInfo.getProvider());
				member.setProviderId(oAuth2UserInfo.getProviderId());
				member.setProfileImg(oAuth2UserInfo.getProfileImage());

			} else {
				// ── 케이스 C: 완전 신규 → 자동 회원가입
				member = Member.builder()
					.loginId(oAuth2UserInfo.getProviderId())
					.name(oAuth2UserInfo.getName())
					.nickname(oAuth2UserInfo.getNickname())
					.email(socialEmail)
					.profileImg(oAuth2UserInfo.getProfileImage())
					.provider(oAuth2UserInfo.getProvider())
					.providerId(oAuth2UserInfo.getProviderId())
					.build();
			}
		}
		
		memberRepository.save(member);
			
		
		
		// 4. 저장 후 PrincipalDetails(신분증) 반환
		return new PrincipalDetails(member, oAuth2User.getAttributes());
	
	}
				
}
