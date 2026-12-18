package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	List<Notification> findByMemberMemberIdAndIsReadFalseOrderByCreatedAtDesc(Long memberId);
	List<Notification> findByMemberMemberIdOrderByCreatedAtDesc(Long memberId);
	Integer countByMemberMemberIdAndIsReadFalse(Long memberId);
	
}
