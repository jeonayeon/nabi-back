package com.nabi.controller.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.FeaturePolicyDto;
import com.nabi.service.admin.AdminSettingService;

@RestController
public class AdminSettingController {

	@Autowired
	private AdminSettingService adminSettingService;


	// 1. 이용 한도 목록
	@PostMapping("/admin/setting/featureLimitList")
	public List<FeaturePolicyDto> featureLimitList() throws Exception {

		return adminSettingService.featureLimitList();
	}


	// 2. 이용 한도 수정
	@PostMapping("/admin/setting/featureLimitUpdate")
	public void featureLimitUpdate(@RequestBody FeaturePolicyDto featurePolicyDto,
								   @AuthenticationPrincipal PrincipalDetails principalDetails) throws Exception {

		Long adminId = (principalDetails == null) ? null : principalDetails.getMember().getMemberId();

		adminSettingService.featureLimitUpdate(featurePolicyDto, adminId);
	}
}