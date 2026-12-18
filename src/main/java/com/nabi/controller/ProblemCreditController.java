package com.nabi.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.credit.ProblemCreditPolicyDto;
import com.nabi.service.credit.ProblemCreditQueryService;
import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class ProblemCreditController {

    private final ProblemCreditQueryService
            problemCreditQueryService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;

    // 문제풀이 크레딧 정책 조회
    @GetMapping("/credit-policy")
    public ResponseEntity<ProblemCreditPolicyDto>
            getCreditPolicy(Authentication authentication) {

        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);

        ProblemCreditPolicyDto result =
                problemCreditQueryService
                    .getCreditPolicy(memberId);

        return ResponseEntity.ok(result);
    }
}