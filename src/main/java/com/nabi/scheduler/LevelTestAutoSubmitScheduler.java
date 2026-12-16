
package com.nabi.scheduler;

import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.service.LevelTestService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class LevelTestAutoSubmitScheduler {

    private final LevelTestSessionRepository
            levelTestSessionRepository;

    private final LevelTestService
            levelTestService;


    // ========================================
    // 제한 시간 초과 레벨테스트 자동 제출
    // ========================================

    @Scheduled(
            fixedDelay = 5000,
            initialDelay = 10000
    )
    public void autoSubmitExpiredTests() {

        List<Object[]> candidates;

        // 1. 실행 중인 응시 세션 조회
        try {

            candidates =
                    levelTestSessionRepository
                            .findAutoSubmitCandidates();

        } catch (Exception e) {

            log.error(
                    "자동 제출 대상 조회 실패",
                    e
            );

            return;
        }


        // 2. 대상 세션이 없으면 종료
        if (candidates.isEmpty()) {

            return;
        }


        // 3. 세션별 시간 초과 확인
        for (Object[] candidate : candidates) {

            Long sessionId =
                    ((Number) candidate[0]).longValue();

            Long memberId =
                    ((Number) candidate[1]).longValue();

            try {

                boolean submitted =
                        levelTestService
                                .autoSubmitIfExpired(
                                        memberId,
                                        sessionId
                                );


                // 4. 자동 제출 성공 로그
                if (submitted) {

                    log.info(
                            "자동 제출 완료: "
                            + "sessionId={}, memberId={}",
                            sessionId,
                            memberId
                    );
                }

            } catch (Exception e) {

                // 특정 세션 실패 시
                // 다른 세션은 계속 처리
                log.error(
                        "자동 제출 실패: "
                        + "sessionId={}, memberId={}",
                        sessionId,
                        memberId,
                        e
                );
            }
        }
    }
}
