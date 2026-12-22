package com.nabi.controller.plan;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanCreditService;

/**
 * 플랜을 저장할 크레딧이 없으면 만들기 단계의 AI도 부르지 않게 막는다 (차감은 저장할 때만 한다).
 * 막을 주소는 PlanMembershipWebConfig에 있다.
 */
@Component
public class PlanCreditInterceptor implements HandlerInterceptor {



	@Autowired
	private PlanCreditService planCreditService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;   // CORS 사전 요청

		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !(auth.getPrincipal() instanceof PrincipalDetails)) return true;   // 로그인 검사는 시큐리티가 함
        planCreditService.checkPlanSave(((PrincipalDetails) auth.getPrincipal()).getMember().getMemberId());
        return true;
	}
}
