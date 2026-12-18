package com.nabi.controller.plan;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanMembershipService;

/**
 * 플랜 만들기·수정하기·주간 점검·학습 제안 API를 프리미엄 멤버십이 있는 학생만 부르게 막는다.
 * 막을 주소는 PlanMembershipWebConfig에 있다. 보기·할 일 체크·끝내기는 막지 않는다.
 */
@Component
public class PlanMembershipInterceptor implements HandlerInterceptor {

	@Autowired
	private PlanMembershipService planMembershipService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;   // CORS 사전 요청

		Long memberId = memberId();
		if (memberId == null) return true;                                   // 로그인 검사는 시큐리티가 함
		if (planMembershipService.isPremium(memberId)) return true;

		response.setStatus(HttpServletResponse.SC_FORBIDDEN);
		response.setContentType("application/json;charset=UTF-8");
		response.getWriter().write("{\"error\":\"" + PlanMembershipService.DENIED
				+ "\",\"message\":\"플래너는 프리미엄 멤버십에서 쓸 수 있어요\"}");
		return false;
	}

	private Long memberId() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !(auth.getPrincipal() instanceof PrincipalDetails)) return null;
		return ((PrincipalDetails) auth.getPrincipal()).getMember().getMemberId();
	}
}
