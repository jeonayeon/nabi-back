package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

}
