
package com.nabi.util;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class AuthenticatedMemberUtil {

    private final MemberRepository memberRepository;


    // ========================================
    // 1. 로그인 회원 ID 조회
    // ========================================

    public Long getMemberId(
        Authentication authentication
    ) {

        // 1-1. 인증 여부 확인
        if (
            authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof
                AnonymousAuthenticationToken
        ) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "회원 인증이 필요합니다."
            );
        }


        // 1-2. 인증된 로그인 ID 조회
        String loginId = authentication.getName();


        // 1-3. 로그인 ID 유효성 확인
        if (loginId == null || loginId.isBlank()) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "회원 인증 정보가 올바르지 않습니다."
            );
        }


        // 1-4. 실제 회원 정보 조회
        Member member =
                memberRepository
                    .findByLoginId(loginId)
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.UNAUTHORIZED,
                            "인증된 회원 정보가 존재하지 않습니다."
                        )
                    );


        // 1-5. 실제 회원 PK 반환
        return member.getMemberId();
    }
}
