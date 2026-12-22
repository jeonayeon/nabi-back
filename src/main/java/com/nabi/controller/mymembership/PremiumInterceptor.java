package com.nabi.controller.mymembership;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.membership.PremiumCheckService;

/**
 * 족보·입시 컨설팅 API 앞을 지키는 "문지기".
 *
 * 인터셉터란?
 *   요청이 컨트롤러에 도착하기 "직전"에 먼저 실행되는 코드.
 *   여기서 true 를 돌려주면 요청이 원래대로 컨트롤러로 가고,
 *   false 를 돌려주면 컨트롤러까지 가지 않고 여기서 끝난다.
 *   덕분에 컨트롤러 코드를 하나도 안 고치고 여러 API 를 한 번에 막을 수 있다.
 *
 * 어떤 주소에서 실행될지는 PremiumWebConfig 에서 정한다.
 * (여기는 "어떻게 막을지", PremiumWebConfig 는 "어디를 막을지")
 */
@Component
public class PremiumInterceptor implements HandlerInterceptor {

	// 프리미엄 멤버십이 있는지 확인해 주는 서비스
	@Autowired
	private PremiumCheckService premiumCheckService;

	// 컨트롤러로 가기 직전에 실행된다. true = 통과, false = 막음
	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		// 1) OPTIONS 요청은 무조건 통과.
		//    브라우저가 다른 주소(프론트 ↔ 백엔드)로 요청을 보내기 전에 "보내도 돼?" 하고 먼저 묻는 요청(CORS 사전 요청)이다.
		//    로그인 정보도 없이 오기 때문에 여기서 막으면 진짜 요청까지 실패한다.
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;

		// 2) 로그인한 회원 번호를 꺼낸다.
		//    로그인 안 했으면(null) 그냥 통과시킨다. 로그인 검사는 스프링 시큐리티가 따로 하기 때문에
		//    여기서는 "로그인은 했는데 멤버십이 없는 경우"만 신경 쓰면 된다.
		Long memberId = memberId();
		if (memberId == null) return true;

		// 3) 프리미엄 멤버십이 있으면 통과
		if (premiumCheckService.isPremium(memberId)) return true;

		// 4) 여기까지 왔으면 멤버십이 없는 것 → 403(권한 없음)으로 막는다.
		//    응답 예) {"error":"MEMBERSHIP_REQUIRED","message":"족보는 프리미엄 멤버십에서 쓸 수 있어요"}
		//    프론트는 error 값으로 "멤버십 필요" 상황인지 알 수 있고, message 는 그대로 사용자에게 보여주면 된다.
		response.setStatus(HttpServletResponse.SC_FORBIDDEN);               // 403
		response.setContentType("application/json;charset=UTF-8");          // 한글 안 깨지게 UTF-8
		response.getWriter().write("{\"error\":\"" + PremiumCheckService.DENIED
				+ "\",\"message\":\"" + message(request.getServletPath()) + "\"}");
		return false;   // 컨트롤러로 보내지 않음
	}

	// 요청 주소를 보고 사용자에게 보여줄 안내 문구를 고른다.
	// getServletPath(): 서버 앞부분 경로를 뺀 "/jokbo/trend" 같은 주소
	private String message(String path) {
		if (path.startsWith("/jokbo")) return "족보는 프리미엄 멤버십에서 쓸 수 있어요";
		if (path.startsWith("/consult")) return "입시 컨설팅은 프리미엄 멤버십에서 쓸 수 있어요";
		return "프리미엄 멤버십에서 쓸 수 있어요";   // 나중에 다른 주소를 추가했을 때 쓰는 기본 문구
	}

	// 지금 로그인한 회원의 번호를 꺼낸다. 로그인 안 했으면 null.
	// 컨트롤러에서는 @AuthenticationPrincipal 로 받지만, 인터셉터에는 그게 없어서
	// 스프링 시큐리티가 로그인 정보를 보관하는 SecurityContextHolder 에서 직접 꺼낸다.
	private Long memberId() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		// 로그인 정보가 없거나, 우리 회원 정보(PrincipalDetails)가 아니면(예: 익명 사용자) null
		if (auth == null || !(auth.getPrincipal() instanceof PrincipalDetails)) return null;
		return ((PrincipalDetails) auth.getPrincipal()).getMember().getMemberId();
	}
}
