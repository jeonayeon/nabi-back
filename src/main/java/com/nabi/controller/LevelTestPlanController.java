package com.nabi.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.leveltest.LevelTestPlanLinkService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/level-test/plan")
public class LevelTestPlanController {

    private final LevelTestPlanLinkService
            levelTestPlanLinkService;

    /**
     * 기존 플랜의 레벨테스트 학습 제안 조회
     */
    @GetMapping("/suggestions")
    public ResponseEntity<Map<String, Object>> getSuggestions(

            @AuthenticationPrincipal
            PrincipalDetails principalDetails,

            @RequestParam("planType")
            String planType
    ) {

        if (principalDetails == null) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        Long memberId =
                principalDetails.getMember().getMemberId();

        return ResponseEntity.ok(
                levelTestPlanLinkService.getPlanSuggestions(
                        memberId,
                        planType
                )
        );
    }
    
    /**
     * 신규 플랜 생성용 레벨테스트 학습 제안 조회
     */
    @GetMapping("/recommendations")
    public ResponseEntity<Map<String, Object>> getRecommendations(

            @AuthenticationPrincipal
            PrincipalDetails principalDetails,

            @RequestParam("planType")
            String planType
    ) {

        if (principalDetails == null) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        Long memberId =
                principalDetails.getMember().getMemberId();

        return ResponseEntity.ok(
                levelTestPlanLinkService
                    .getAvailableRecommendations(
                            memberId,
                            planType
                    )
        );
    }
}