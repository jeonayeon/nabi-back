package com.nabi.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.nabi.config.jwt.CustomerLogoutHandler;
import com.nabi.config.jwt.JwtAuthenticationFilter;
import com.nabi.config.jwt.JwtAuthorizationFilter;
import com.nabi.config.oauth.OAuth2SuccessHandler;
import com.nabi.config.oauth.PrincipalOAuth2UserService;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.MemberService;


// 8. SecurityConfig : 총 경비 규칙서, 지금까지 만든 모든 필터/핸들러/서비스를 한데 묶는 설정



@Configuration
@EnableWebSecurity
public class SecurityConfig {
   
   @Autowired
   private MemberRepository memberRepository;
   
   @Autowired
   private CustomerLogoutHandler customerLogoutHandler;
   
   @Autowired
   private PrincipalOAuth2UserService principalOAuth2UserService;
	
   @Autowired
   private OAuth2SuccessHandler oAuth2SuccessHandler;

   @Autowired
   @Lazy
   private MemberService memberSerivce;
   
   
   
   // 1. 인증 매니저(AuthenticationManager)를 빈으로 등록
   //      -> Spring이 이미 만들어 둔 매니저를 꺼내서, 매표소(JwtAuthenticationFilter)에 넘겨주려고 등록
   @Bean
   public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
      return authenticationConfiguration.getAuthenticationManager();
   }
   
   
   
   // 2. 경비 규칙(SecurityFilterChain) 설정
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AuthenticationManager authenticationManager) throws Exception {
       
       //   1) 기본 설정 : CORS 허용 / CSRF 끄기 / 세션 끄기(JWT 쓰니까 세션 불필요)
        http.cors() // 다른 도메인 접근 허용
            .and()
            .csrf().disable()
            .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS); // session 비활성화
            
        
        //   2) --- 일반 로그인 : formLogin이랑 httpBasic 끄고, 매표소(JwtAuthenticationFilter) 배치
        http.formLogin().disable()
           .httpBasic().disable()
           .addFilterAt(new JwtAuthenticationFilter(authenticationManager, memberSerivce), UsernamePasswordAuthenticationFilter.class);
           
        //      --- 소셜 로그인 : OAuth2 설정 (카카오/네이버)
		http.oauth2Login()
			.authorizationEndpoint().baseUri("/api/oauth2/authorization") // 로그인 시작 경로
			.and()
			.redirectionEndpoint().baseUri("/social/*") // 카카오/네이버가 로그인 끝나고 콜백하는 경로
			.and()
			.userInfoEndpoint().userService(principalOAuth2UserService) // 카카오나 네이버로 사용자 정보를 받아 인증 처리
			.and()
			.successHandler(oAuth2SuccessHandler); // 인증 성공 후 토큰 만들어 리액트에 전송
			

		// 3) 인가 규칙 : URL별 접근 권한 + JWT 인가 필터
		http.addFilter(
		        new JwtAuthorizationFilter(
		        		authenticationManager,
		                memberRepository,
		                memberSerivce
		        )
		    )
		    .authorizeRequests()

		    // 관리자 전용 API
		    .antMatchers("/admin/**")
		    .access("hasRole('ADMIN')")

		    // 문제풀이 관련 API 로그인 필수
		    .antMatchers("/api/problems/**")
		    .authenticated()
		    
		    // 업로드 파일 접근 허용
		    .antMatchers("/dupload/**")
		    .permitAll()

		    // 학습 기록 관련 API 로그인 필수
		    .antMatchers("/api/records/**")
		    .authenticated()

		    // 나머지 API 기존 접근 정책 유지
		    .anyRequest()
		    .permitAll();

        
        
        //   4) 로그아웃 시, 쿠키 만료(CustomerLogoutHandler) + 리다이렉트 없이 200 OK 반환
        http.logout(logout->logout
              .addLogoutHandler(customerLogoutHandler)
              .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.OK))
              );
        

        return http.build();
    }
    
    
    
    // 3. 비밀번호 암호화 도구(BCrypt)를 빈(객체)으로 등록
    @Bean
    public BCryptPasswordEncoder encoderPassword() {
       return new BCryptPasswordEncoder();
    }
    
    
    
    
    @Bean
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring().antMatchers("/dupload/**");
    }
    
}