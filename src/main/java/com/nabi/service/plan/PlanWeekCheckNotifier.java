package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.nabi.entity.Member;
import com.nabi.entity.Notification;
import com.nabi.entity.Plan;
import com.nabi.repository.NotificationRepository;
import com.nabi.repository.PlanWeekCheckRepository;

/**
 * 주간 점검 알림 (매주 월요일 오전 9시, 한국 시간)
 * - 대상: 진행 중인 플랜 중 이번 주 점검을 할 수 있는데(첫 주가 아니고 끝나지 않음) 아직 안 한 플랜. 판단은 PlanWeekCheckServiceImpl.isDue와 같다
 * - 알림 설정의 "학습"(notification_settings.study)이 false면 보내지 않는다. 설정이 없으면 켜진 것으로 본다
 * - 알림 목록(notification)에는 토큰이 없어도 저장하고, FCM 실시간 알림은 토큰이 있을 때만 보낸다
 *   그래서 팀원의 MemberServiceImpl.firebaseSendMessage(토큰이 없으면 저장 전에 예외)를 쓰지 않고 여기서 직접 저장·발송한다
 * - 같은 플랜·같은 주에는 한 번만: batch_key = WEEKCHECK:{planId}:{월요일}
 * - status: SENT(실시간 알림까지 보냄), NO_TOKEN(목록에만 저장), FAILED(FCM 발송 실패, 목록에는 있음)
 */
@Component
public class PlanWeekCheckNotifier {

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	private static final String CATEGORY = "PLAN";
	private static final ObjectMapper OM = new ObjectMapper();

	@PersistenceContext
	private EntityManager em;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private PlanWeekCheckRepository planWeekCheckRepository;

	@Autowired(required = false)
	private FirebaseMessaging firebaseMessaging;

	// 주간 점검 화면과 같은 테스트용 날짜 (비어 있으면 오늘)
	@Value("${nabi.weekcheck.today:}")
	private String testToday;

	@Scheduled(cron = "${nabi.weekcheck.notify-cron:0 0 9 * * MON}", zone = "Asia/Seoul")
	public void scheduled() {
		try {
			List<Map<String, Object>> sent = run(today(), false);
			System.out.println("[주간 점검 알림] " + sent.size() + "건 " + sent);
		} catch (Exception e) {
			e.printStackTrace();
			System.out.println("[주간 점검 알림] 실패");
		}
	}

	/**
	 * today가 속한 주의 알림을 보낸다. dryRun이면 저장·발송 없이 대상만 돌려준다
	 * 반환: 플랜마다 { planId, memberId, planType, result } (result: SENT, NO_TOKEN, FAILED, DUPLICATE, OFF, 미리보기면 TARGET)
	 */
	public List<Map<String, Object>> run(LocalDate today, boolean dryRun) {
		LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		TransactionTemplate tx = new TransactionTemplate(transactionManager);

		// 1) 대상 고르기 (읽기만)
		List<Map<String, Object>> targets = tx.execute(s -> {
			List<Map<String, Object>> out = new ArrayList<>();
			List<Plan> plans = em.createQuery(
					"select p from Plan p join fetch p.member where p.status = 'ACTIVE'", Plan.class).getResultList();
			for (Plan p : plans) {
				if (!due(p, monday)) continue;
				Member m = p.getMember();
				if (!"ACTIVE".equals(m.getStatus())) continue;          // 탈퇴·정지 회원은 보내지 않는다
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("planId", p.getPlanId());
				one.put("memberId", m.getMemberId());
				one.put("planType", p.getPlanType());
				one.put("fcmToken", m.getFcmToken());
				one.put("studyOn", studyOn(m.getNotificationSettings()));
				one.put("batchKey", "WEEKCHECK:" + p.getPlanId() + ":" + monday);
				out.add(one);
			}
			return out;
		});

		List<Map<String, Object>> results = new ArrayList<>();
		for (Map<String, Object> t : targets) {
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("planId", t.get("planId"));
			r.put("memberId", t.get("memberId"));
			r.put("planType", t.get("planType"));
			results.add(r);
			if (!Boolean.TRUE.equals(t.get("studyOn"))) {
				r.put("result", "OFF");
				continue;
			}
			if (dryRun) {
				r.put("result", "TARGET");
				r.put("hasToken", hasToken(t));
				continue;
			}
			try {
				r.put("result", sendOne(t, tx));
			} catch (Exception e) {                                    // 한 명이 실패해도 나머지는 보낸다
				e.printStackTrace();
				r.put("result", "ERROR");
			}
		}
		return results;
	}

	// 이번 주 점검을 할 수 있고 아직 안 했는지 (PlanWeekCheckServiceImpl.isDue와 같은 기준)
	private boolean due(Plan p, LocalDate monday) {
		if (!p.getStartDate().isBefore(monday) || p.getEndDate().isBefore(monday)) return false;   // 첫 주, 끝난 플랜
		return planWeekCheckRepository.findFirstByPlan_PlanIdAndWeekStartOrderByCheckIdDesc(p.getPlanId(), monday)
				.map(c -> "PENDING".equals(c.getStatus()))
				.orElse(true);
	}

	// 한 명: 목록에 저장(커밋) → 토큰이 있으면 FCM → 결과를 status에 남긴다
	private String sendOne(Map<String, Object> t, TransactionTemplate tx) {
		String batchKey = (String) t.get("batchKey");
		boolean jeongsi = "JEONGSI".equals(t.get("planType"));
		String title = "주간 점검할 시간이에요";
		String content = "지난주 " + (jeongsi ? "정시" : "내신") + " 플랜 결과를 보고 이번 주 계획을 맞춰 보세요.";
		String link = jeongsi ? "/jeongsiPlaner/weekCheck" : "/naesinPlaner/weekCheck";

		Long notiId = tx.execute(s -> {
			Long dup = em.createQuery("select count(n) from Notification n where n.batchKey = :k", Long.class)
					.setParameter("k", batchKey).getSingleResult();
			if (dup > 0) return null;
			Notification n = Notification.builder()
					.member(em.getReference(Member.class, (Long) t.get("memberId")))
					.category(CATEGORY)
					.title(title)
					.content(content)
					.linkUrl(link)
					.targetType("INDIVIDUAL")
					.batchKey(batchKey)
					.status(hasToken(t) ? "PENDING" : "NO_TOKEN")
					.sentAt(LocalDateTime.now(KST))
					.build();
			return notificationRepository.save(n).getNotiId();
		});
		if (notiId == null) return "DUPLICATE";
		if (!hasToken(t)) return "NO_TOKEN";

		String status;
		try {
			if (firebaseMessaging == null) throw new IllegalStateException("FirebaseMessaging 없음");
			com.google.firebase.messaging.Notification noti = com.google.firebase.messaging.Notification.builder()
					.setTitle(title)
					.setBody(content)
					.build();
			firebaseMessaging.send(Message.builder()
					.setToken((String) t.get("fcmToken"))
					.setNotification(noti)
					.putData("notiId", String.valueOf(notiId))
					.putData("linkUrl", link)
					.build());
			status = "SENT";
		} catch (Exception e) {
			System.out.println("[주간 점검 알림] FCM 실패 member " + t.get("memberId") + ": " + e.getMessage());
			status = "FAILED";
		}
		final String fin = status;
		tx.executeWithoutResult(s -> notificationRepository.findById(notiId).ifPresent(n -> {
			n.setStatus(fin);
			notificationRepository.save(n);
		}));
		return status;
	}

	private static boolean hasToken(Map<String, Object> t) {
		Object v = t.get("fcmToken");
		return v instanceof String && !((String) v).isBlank();
	}

	// notification_settings JSON의 study. 설정이 없거나 읽지 못하면 켜진 것으로 본다
	private static boolean studyOn(String settings) {
		if (settings == null || settings.isBlank()) return true;
		try {
			Object v = OM.readValue(settings, Map.class).get("study");
			return !Boolean.FALSE.equals(v);
		} catch (Exception e) {
			return true;
		}
	}

	private LocalDate today() {
		return testToday == null || testToday.isBlank() ? LocalDate.now(KST) : LocalDate.parse(testToday.trim());
	}
}
