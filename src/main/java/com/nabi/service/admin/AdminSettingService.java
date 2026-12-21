package com.nabi.service.admin;

import java.util.List;

import com.nabi.dto.FeaturePolicyDto;

public interface AdminSettingService {

	// 1. 이용 한도 목록 조회
	List<FeaturePolicyDto> featureLimitList() throws Exception;

	// 2. 이용 한도 수정
	void featureLimitUpdate(FeaturePolicyDto featurePolicyDto, Long adminId) throws Exception;
}