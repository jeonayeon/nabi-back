package com.nabi.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.web.bind.annotation.PathVariable;

import com.nabi.service.GradingQueryService;
import com.nabi.dto.grading.GradingQueryQuestionDto;

import com.nabi.dto.history.SolutionHistoryResponseDto;
import com.nabi.dto.history.SolutionHistorySummaryDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.SolutionHistoryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/records/history")
public class SolutionHistoryController {

	private final SolutionHistoryService solutionHistoryService;
	private final MemberRepository memberRepository;
	private final GradingQueryService gradingQueryService;


    // ========================================
    // 1. 월간 풀이 통계 조회
    // ========================================

    @GetMapping("/summary")
    public ResponseEntity<SolutionHistorySummaryDto> getSummary(

            @RequestParam(value = "year", required = false)
            Integer year,

            @RequestParam(value = "month", required = false)
            Integer month,

            Authentication authentication
    ) {

        // 1-1. 로그인 회원 ID 확인
        Long memberId = getAuthenticatedMemberId(authentication);

        // 1-2. 월간 풀이 통계 조회
        SolutionHistorySummaryDto response =
                solutionHistoryService.getSummary(
                        memberId,
                        year,
                        month
                );

        // 1-3. 응답 반환
        return ResponseEntity.ok(response);
    }

    // ========================================
    // 2. 날짜별 풀이내역 조회
    // ========================================

    @GetMapping
    public ResponseEntity<SolutionHistoryResponseDto> getHistory(

            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date,

            @RequestParam(value = "learningType", required = false)
            String learningType,

            @RequestParam(value = "subjectCode", required = false)
            String subjectCode,

            @RequestParam(value = "planType", required = false)
            String planType,

            @RequestParam(value = "keyword", required = false)
            String keyword,

            @RequestParam(value = "page", defaultValue = "0")
            Integer page,

            @RequestParam(value = "size", defaultValue = "20")
            Integer size,

            Authentication authentication
    ) {

        // 2-1. 로그인 회원 ID 확인
        Long memberId = getAuthenticatedMemberId(authentication);

        // 2-2. 풀이내역 조회
        SolutionHistoryResponseDto response =
                solutionHistoryService.getHistory(
                        memberId,
                        date,
                        learningType,
                        subjectCode,
                        planType,
                        keyword,
                        page,
                        size
                );

        // 2-3. 응답 반환
        return ResponseEntity.ok(response);
    }


    // ========================================
    // 3. JWT 인증 회원 ID 조회
    // ========================================

    private Long getAuthenticatedMemberId(
            Authentication authentication
    ) {

        // 3-1. 로그인 여부 확인
        if (authentication == null
                || !authentication.isAuthenticated()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        // 3-2. JWT 인증된 회원의 로그인 ID
        String loginId = authentication.getName();

        // 3-3. 실제 회원 정보 조회
        Member member = memberRepository
                .findByLoginId(loginId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "회원 정보를 확인할 수 없습니다."
                ));

        // 3-4. 회원 ID 반환
        return member.getMemberId();
    }
    
	 // ========================================
	 // 4. 풀이내역 문항 상세 조회
	 // ========================================
	 @GetMapping("/{resultId}")
	 public ResponseEntity<GradingQueryQuestionDto> getHistoryQuestion(
	         @PathVariable("resultId") Long resultId,
	         Authentication authentication
	 ) {
	
	     // 4-1. 로그인 회원 ID 조회
	     Long memberId = getAuthenticatedMemberId(authentication);
	
	     // 4-2. 문항 상세 조회
	     GradingQueryQuestionDto response =
	             gradingQueryService.getHistoryQuestion(
	                     memberId,
	                     resultId
	             );
	
	     // 4-3. 응답 반환
	     return ResponseEntity.ok(response);
	 }

}