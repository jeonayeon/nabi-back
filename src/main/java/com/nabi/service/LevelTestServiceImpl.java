package com.nabi.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.LevelTestStatusResponseDto;
import com.nabi.repository.LevelTestSessionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LevelTestServiceImpl
        implements LevelTestService {

    // ========================================
    // 1. Repository
    // ========================================
    private final LevelTestSessionRepository
            levelTestSessionRepository;

    // ========================================
    // 2. 레벨테스트 상태값
    // ========================================
    private static final String STATUS_COMPLETED =
            "COMPLETED";

    // ========================================
    // 3. 레벨테스트 완료 여부 조회
    // ========================================
    @Override
    public LevelTestStatusResponseDto getLevelTestStatus(
            Long memberId
    ) {

        boolean testCompleted =
                levelTestSessionRepository
                    .existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
                            memberId,
                            STATUS_COMPLETED
                    );

        return LevelTestStatusResponseDto.builder()
                .success(true)
                .testCompleted(testCompleted)
                .build();
    }

}