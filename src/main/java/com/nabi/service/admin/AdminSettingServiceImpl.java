package com.nabi.service.admin;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.FeaturePolicyDto;
import com.nabi.entity.FeaturePolicy;
import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.repository.MemberRepository;

@Service
public class AdminSettingServiceImpl implements AdminSettingService {

	@Autowired
	private FeaturePolicyRepository featurePolicyRepository;

	@Autowired
	private MemberRepository memberRepository;


	// 1. 이용 한도 목록 조회
	@Override
	@Transactional(readOnly = true)
	public List<FeaturePolicyDto> featureLimitList() throws Exception {

		return featurePolicyRepository.findAllByOrderByFeatureCodeAsc()
									  .stream()
									  .map(FeaturePolicy::toDto)
									  .collect(Collectors.toList());
	}


	// 2. 이용 한도 수정
	//    limitPeriod가 있으면 '사용 한도 정책' -> 무료/프리미엄 한도를 고치고,
	//    없으면 'AI 크레딧 차감 정책' -> 크레딧 차감량만 고친다
	@Override
	@Transactional
	public void featureLimitUpdate(FeaturePolicyDto featurePolicyDto, Long adminId) throws Exception {

		FeaturePolicy policy = featurePolicyRepository.findById(featurePolicyDto.getFeatureCode())
							   .orElseThrow(() -> new Exception("존재하지 않는 기능 코드입니다. : " + featurePolicyDto.getFeatureCode()));

		// 기능 자체 on/off는 두 종류 공통
		if (featurePolicyDto.getIsEnabled() != null) {
			policy.setIsEnabled(featurePolicyDto.getIsEnabled());
		}

		if (policy.getLimitPeriod() != null) {
			// 사용 한도 정책
			if (featurePolicyDto.getFreeEnabled() != null)    policy.setFreeEnabled(featurePolicyDto.getFreeEnabled());
			if (featurePolicyDto.getPremiumEnabled() != null) policy.setPremiumEnabled(featurePolicyDto.getPremiumEnabled());
			policy.setFreeLimit(featurePolicyDto.getFreeLimit());
			policy.setPremiumLimit(featurePolicyDto.getPremiumLimit());

		} else {
			// AI 크레딧 차감 정책
			policy.setCreditCost(featurePolicyDto.getCreditCost());
		}

		// 누가 고쳤는지 기록 (updated_at은 @UpdateTimestamp가 자동 갱신)
		if (adminId != null) {
			memberRepository.findById(adminId).ifPresent(policy::setUpdatedBy);
		}

		featurePolicyRepository.save(policy);
	}
}