
package com.nabi.controller;

import com.nabi.dto.leveltest.LevelTestSubjectHistoryDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.leveltest.LevelTestOptionsDto;
import com.nabi.dto.leveltest.LevelTestStartRequestDto;
import com.nabi.dto.leveltest.LevelTestStartResponseDto;
import java.util.Map;

import com.nabi.repository.LevelTestSessionRepository;

import com.nabi.repository.MemberRepository;
import com.nabi.service.LevelTestService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.PathVariable;

import com.nabi.dto.leveltest.LevelTestSolveResponseDto;

import org.springframework.web.bind.annotation.PutMapping;

import com.nabi.dto.leveltest.LevelTestAnswerRequestDto;
import com.nabi.dto.leveltest.LevelTestAnswerResponseDto;
import com.nabi.dto.leveltest.LevelTestTimerResponseDto;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto;

import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto;
import com.nabi.dto.leveltest.LevelTestHomeResponseDto;
import com.nabi.service.LevelTestHomeService;
import com.nabi.service.LevelTestAnalysisService;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto;
import com.nabi.service.LevelTestHistoryService;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto;
import com.nabi.service.LevelTestCompareService;
import org.springframework.web.bind.annotation.RequestParam;
import com.nabi.dto.leveltest.LevelTestAnalysisCreditDto;

import com.nabi.service.leveltest.LevelTestAnalysisCreditQueryService;

import com.nabi.dto.leveltest.LevelTestResultResponseDto;
import com.nabi.service.LevelTestResultService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/level-test")
public class LevelTestController {

	private final LevelTestService levelTestService;

	private final MemberRepository memberRepository;

	private final LevelTestSessionRepository levelTestSessionRepository;
	
	private final LevelTestAnalysisService levelTestAnalysisService;
	
	private final LevelTestResultService levelTestResultService;
	
	private final LevelTestHomeService levelTestHomeService;
	
	private final LevelTestHistoryService levelTestHistoryService;
	
	private final LevelTestCompareService levelTestCompareService;
	
	private final LevelTestAnalysisCreditQueryService levelTestAnalysisCreditQueryService;
	
	// ========================================
	// 레벨테스트 응시 완료 여부 조회
	// ========================================

	@GetMapping("/status")
	public Map<String, Boolean> getLevelTestStatus(
	        Authentication authentication
	) {

	    Long memberId = getMemberId(authentication);

	    boolean isTestCompleted =
	            levelTestSessionRepository
	                .existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
	                        memberId,
	                        "COMPLETED"
	                );

	    return Map.of(
	            "success", true,
	            "isTestCompleted", isTestCompleted
	    );
	}


    // ========================================
    // 1. 레벨테스트 응시 조건 조회
    // ========================================

    @GetMapping("/options")
    public LevelTestOptionsDto getOptions(
            Authentication authentication
    ) {

        getMemberId(authentication);

        return levelTestService.getOptions();
    }


    // ========================================
    // 2. 레벨테스트 시작
    // ========================================

    @PostMapping("/start")
    public LevelTestStartResponseDto startTest(
            @RequestBody LevelTestStartRequestDto request,
            Authentication authentication
    ) {

        Long memberId =
                getMemberId(authentication);

        return levelTestService.startTest(
                memberId,
                request
        );
    }


    // ========================================
    // 3. 로그인 회원 ID 조회
    // ========================================

    private Long getMemberId(
            Authentication authentication
    ) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        return memberRepository.findByLoginId(
                    authentication.getName()
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "회원 정보를 확인할 수 없습니다."
                        )
                )
                .getMemberId();
    }
    
    @GetMapping("/{sessionId}")
    public LevelTestSolveResponseDto getSolve(
            @PathVariable Long sessionId,
            Authentication authentication
    ) {

        Long memberId = getMemberId(authentication);

        return levelTestService.getSolve(
                memberId,
                sessionId
        );
    }
    
	 // ========================================
	 // 레벨테스트 학생 답안 자동 저장
	 // ========================================
	
	 @PutMapping("/{sessionId}/answers/{sessionQuestionId}")
	 public LevelTestAnswerResponseDto saveAnswer(
	
	         @PathVariable Long sessionId,
	
	         @PathVariable Long sessionQuestionId,
	
	         @RequestBody LevelTestAnswerRequestDto request,
	
	         Authentication authentication
	
	 ) {
	
	     Long memberId =
	             getMemberId(authentication);
	
	     return levelTestService.saveAnswer(
	             memberId,
	             sessionId,
	             sessionQuestionId,
	             request
	     );
	 }
	 
	// ========================================
	// 타이머 시작 및 재시작
	// ========================================

	@PostMapping("/{sessionId}/timer/start")
	public LevelTestTimerResponseDto startTimer(

	        @PathVariable Long sessionId,
	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestService.startTimer(
	            memberId,
	            sessionId
	    );
	}


	// ========================================
	// 타이머 일시정지
	// ========================================

	@PostMapping("/{sessionId}/timer/pause")
	public LevelTestTimerResponseDto pauseTimer(

	        @PathVariable Long sessionId,
	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestService.pauseTimer(
	            memberId,
	            sessionId
	    );
	}


	// ========================================
	// 타이머 상태 조회
	// ========================================

	@GetMapping("/{sessionId}/timer")
	public LevelTestTimerResponseDto getTimer(

	        @PathVariable Long sessionId,
	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestService.getTimer(
	            memberId,
	            sessionId
	    );
	}
	
	// ========================================
	// 레벨테스트 제출 및 자동 채점
	// ========================================

	@PostMapping("/{sessionId}/submit")
	public LevelTestSubmitResponseDto submitTest(

	        @PathVariable Long sessionId,

	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestService.submitTest(
	            memberId,
	            sessionId
	    );
	}
	
	// ========================================
	// 레벨테스트 AI 종합 학습 분석
	// ========================================

	@PostMapping("/{sessionId}/analyze")
	public LevelTestAnalysisResponseDto analyzeTest(

	        @PathVariable Long sessionId,

	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestAnalysisService.analyzeTest(
	            memberId,
	            sessionId
	    );
	}
	
	// ========================================
	// 레벨테스트 결과 조회
	// ========================================

	@GetMapping("/{sessionId}/result")
	public LevelTestResultResponseDto getResult(

	        @PathVariable Long sessionId,

	        Authentication authentication

	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestResultService.getResult(
	            memberId,
	            sessionId
	    );
	}
	
	// ========================================
	// 레벨테스트 홈 화면 조회
	// ========================================
	@GetMapping("/home")
	public LevelTestHomeResponseDto getHome(
	        Authentication authentication
	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestHomeService.getHome(memberId);
	}
	
	// ========================================
	// 레벨테스트 응시 기록 조회
	// ========================================
	@GetMapping("/history")
	public LevelTestHistoryResponseDto getHistory(
	        Authentication authentication
	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestHistoryService.getHistory(memberId);
	}
	
	// ========================================
	// 레벨테스트 결과 비교 조회
	// ========================================
	@GetMapping("/compare")
	public LevelTestCompareResponseDto getCompare(
	        Authentication authentication,
	        @RequestParam(
	                value = "sessionId",
	                required = false
	        ) Long sessionId
	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestCompareService.getCompare(
	            memberId,
	            sessionId
	    );
	}
	
	// ========================================
	// 레벨테스트 AI 분석 예상 크레딧 조회
	// ========================================
	@GetMapping("/analysis-credit")
	public LevelTestAnalysisCreditDto getAnalysisCredit(

	        Authentication authentication,

	        @RequestParam(
	                value = "sessionId",
	                required = false
	        ) Long sessionId
	) {

	    Long memberId = getMemberId(authentication);

	    return levelTestAnalysisCreditQueryService
	            .getAnalysisCredit(
	                    memberId,
	                    sessionId
	            );
	}

	@GetMapping("/home/active")
	public LevelTestHomeResponseDto getActiveHome(Authentication authentication) {
		return levelTestHomeService.getActiveHome(getMemberId(authentication));
	}

	@GetMapping("/history/subject")
	public LevelTestSubjectHistoryDto getSubjectHistory(
			Authentication authentication,
			@RequestParam("subject") String subject,
			@RequestParam(value = "page", defaultValue = "0") int page) {
		return levelTestHistoryService.getSubjectHistory(getMemberId(authentication), subject, page);
	}
}
