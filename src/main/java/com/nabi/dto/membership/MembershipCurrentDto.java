package com.nabi.dto.membership;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipCurrentDto {

    // 이용권 기본 정보
    private Long membershipUserId;
    private Long membershipId;
    private String type;
    private String membershipName;
    private Integer durationMonths;
    private Integer price;
    private String status;

    // 이용 기간
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private LocalDateTime nextPayAt;

    // 자동 결제 및 해지
    private Boolean autoPayment;
    private Boolean cancelScheduled;
    private LocalDateTime cancelAt;

    // 변경 예정 이용권
    private Long nextMembershipId;
    private Integer nextDurationMonths;
    private Integer nextPrice;

    // AI 크레딧
    private Boolean creditInitialized;
    private Integer monthlyCredits;
    private Integer usedCredits;
    private Integer remainingCredits;
    private LocalDateTime creditPeriodStart;
    private LocalDateTime creditPeriodEnd;

    // 이용 제한
    private Integer monthlyUploadLimit;
    private Integer imageUploadLimit;
    private Integer pdfPageLimit;
    private Integer imageSizeLimit;
    private Integer gradingQuestionLimit;
    private Integer retryLimit;
    
    private Integer usedUploadPages;
    private Integer remainingUploadPages;
    private Long unknownUploadFileCount;
    private Boolean uploadUsageComplete;

}