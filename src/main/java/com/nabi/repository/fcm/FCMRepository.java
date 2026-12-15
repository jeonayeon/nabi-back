package com.nabi.repository.fcm;

import java.time.LocalDateTime;

import javax.transaction.Transactional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.nabi.entity.QMember;
import com.nabi.entity.QNotification;
import com.querydsl.jpa.impl.JPAQueryFactory;



@Repository
public class FCMRepository {
	
	@Autowired
	private JPAQueryFactory jpaQueryFactory;
	
	
	@Transactional
	public void updateFcmToken(Long memberId, String fcmToken) throws Exception {
		
		QMember member = QMember.member;
		
		jpaQueryFactory.update(member)
					   .set(member.fcmToken, fcmToken)
					   .where(member.memberId.eq(memberId))
					   .execute();
	}
	
	@Transactional
	public void updateFcmConfirm(Long notiId) throws Exception {
		
		QNotification notification = QNotification.notification;
		
		jpaQueryFactory.update(notification)
					   .set(notification.isRead, true)
					   .set(notification.readAt, LocalDateTime.now())
					   .where(notification.notiId.eq(notiId))
					   .execute();
	}

}
