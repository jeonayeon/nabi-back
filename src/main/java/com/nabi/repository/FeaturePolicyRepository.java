package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.FeaturePolicy;

public interface FeaturePolicyRepository extends JpaRepository<FeaturePolicy, String> {

}
