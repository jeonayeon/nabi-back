package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.FeaturePolicy;

public interface FeaturePolicyRepository extends JpaRepository<FeaturePolicy, String> {

	// 코드순 정렬 - AI_GRADING_* 처럼 같은 계열이 붙어서 나옴
	List<FeaturePolicy> findAllByOrderByFeatureCodeAsc();
}