package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.GuideSetting;
import com.nabi.entity.GuideSettingId;

public interface GuideSettingRepository extends JpaRepository<GuideSetting, GuideSettingId> {

}
