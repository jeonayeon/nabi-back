
package com.nabi.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.client.AiLevelTestClient;

import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto;


import com.nabi.service.LevelTestAnalysisTransactionService.AnalysisPreparation;
import com.nabi.service.leveltest.LevelTestPlanLinkService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LevelTestAnalysisServiceImpl implements LevelTestAnalysisService {

    private final AiLevelTestClient aiLevelTestClient;

    private final LevelTestAnalysisTransactionService transactionService;
    
    // 레벨테스트 학습 제안 플랜 연동
    private final LevelTestPlanLinkService levelTestPlanLinkService;


    // ========================================
    // AI 종합 학습 분석
    // ========================================

    @Override
    public LevelTestAnalysisResponseDto analyzeTest(
            Long memberId,
            Long sessionId
    ) {

        // 1. 분석 요청 준비 및 ANALYZING 상태 저장
        AnalysisPreparation preparation =
                transactionService.prepareAnalysis(
                        memberId,
                        sessionId
                );


        // 2. 이미 분석된 세션은 기존 결과 반환
        if (preparation.getExistingResponse() != null) {

            // 미반영 학습 제안 연동 재시도
            linkPlanSuggestions(memberId, sessionId);

            return preparation.getExistingResponse();
        }


        try {

            log.info(
                    "레벨테스트 AI 분석 시작: "
                    + "memberId={}, sessionId={}",
                    memberId,
                    sessionId
            );


            // 3. Python AI 서버 호출
            // DB 트랜잭션 없이 실행
            LevelTestAnalysisResponseDto response =
                    aiLevelTestClient.analyzeLevelTest(
                            preparation.getRequest()
                    );


            // 4. AI 분석 결과 DB 저장
            LevelTestAnalysisResponseDto savedResponse =
                    transactionService.completeAnalysis(
                            memberId,
                            sessionId,
                            response,
                            preparation.getCreditRequestKey()
                    );

            log.info(
                    "레벨테스트 AI 분석 완료: "
                    + "memberId={}, sessionId={}",
                    memberId,
                    sessionId
            );

            // AI 분석 결과 저장 완료 후 학습 제안 연동
            linkPlanSuggestions(memberId, sessionId);

            return savedResponse;


        } catch (Exception e) {

            log.error(
                    "레벨테스트 AI 분석 실패: "
                    + "memberId={}, sessionId={}",
                    memberId,
                    sessionId,
                    e
            );


            // 5. 분석 실패 시 SUBMITTED 상태 복구
            try {

            	transactionService.restoreSubmittedStatus(
            	        memberId,
            	        sessionId,
            	        preparation.getCreditRequestKey()
            	);

            } catch (Exception restoreError) {

                log.error(
                        "레벨테스트 분석 상태 복구 실패: "
                        + "sessionId={}",
                        sessionId,
                        restoreError
                );
            }


            // 6. 오류 응답 반환
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "AI 종합 학습 분석에 실패했습니다. "
                    + "다시 시도해 주세요.",
                    e
            );
        }
    }
    
	 // ========================================
	 // 레벨테스트 학습 제안 플랜 연동
	 // ========================================
	
	 private void linkPlanSuggestions(
	         Long memberId,
	         Long sessionId
	 ) {
	
	     try {
	
	         int savedCount =
	                 levelTestPlanLinkService.linkToActivePlan(
	                         memberId,
	                         sessionId
	                 );
	
	         log.info(
	                 "레벨테스트 학습 제안 연동 처리: "
	                 + "memberId={}, sessionId={}, savedCount={}",
	                 memberId,
	                 sessionId,
	                 savedCount
	         );
	
	     } catch (Exception e) {
	
	         // 플랜 연동 실패 시에도 기존 AI 분석 결과 유지
	         log.error(
	                 "레벨테스트 학습 제안 연동 실패: "
	                 + "memberId={}, sessionId={}",
	                 memberId,
	                 sessionId,
	                 e
	         );
	     }
	 }
}
