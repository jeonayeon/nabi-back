package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.util.PageInfo;

public interface AdminCertService {
	
	// 1.
	List<AdmissionResultDto> certList(int page) throws Exception;
	PageInfo certPageInfo(int page) throws Exception;
	
	// 2. 
	AdmissionResultDto certDetail(Long proofId) throws Exception;
	
	// 3.
	Long certApprove(Long proofId) throws Exception;
	Long certReject(Long proofId, String rejectReason) throws Exception;

	// 카운트 — 검증 대기, 쿠폰 미지급
	long countByVerificationStatus(String status);
	long countByCouponStatus(String status);
}
