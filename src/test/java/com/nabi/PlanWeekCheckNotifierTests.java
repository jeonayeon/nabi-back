package com.nabi;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.nabi.service.plan.PlanWeekCheckNotifier;

@SpringBootTest
class PlanWeekCheckNotifierTests {

	@Autowired
	private PlanWeekCheckNotifier notifier;

	// 미리보기만: 저장·발송 없이 이번 주 알림 대상만 찍는다
	@Test
	void dryRun() {
		print("이번 주", LocalDate.now());
		print("다음 주 월요일", LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)));
	}

	// 실제로 저장·발송한다. 환경 변수 NABI_NOTIFY_SEND=true일 때만 돈다 (평소 빌드에서는 건너뜀)
	// 다음 주 월요일 기준으로 보내므로, 그 주의 batch_key가 생겨 월요일 9시 스케줄러는 같은 플랜을 다시 보내지 않는다
	@Test
	@EnabledIfEnvironmentVariable(named = "NABI_NOTIFY_SEND", matches = "true")
	void sendNextMonday() {
		LocalDate day = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		List<Map<String, Object>> sent = notifier.run(day, false);
		System.out.println("[주간 점검 알림 발송] " + day + ": " + sent.size() + "건");
		sent.forEach(t -> System.out.println("  " + t));
	}

	private void print(String label, LocalDate day) {
		List<Map<String, Object>> targets = notifier.run(day, true);
		System.out.println("[주간 점검 알림 미리보기] " + label + " " + day + ": " + targets.size() + "건");
		targets.forEach(t -> System.out.println("  " + t));
	}
}
