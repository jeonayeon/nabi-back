package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 주간 점검의 "못 끝낸 할 일 옮기기" 날짜 계산 (DB를 쓰지 않는다. 저장은 PlanWeekCheckServiceImpl)
 *
 * 하루를 오래된 할 일부터 공부 시간 + extra분(평균)까지 채운다. 못 쓴 extra는 다음 날로 넘겨, 하루에 많아야 60분 더 한다. 다 못 채운 것은 다음 날로 밀리고, 같은 교재·범위는 순서를 지킨다.
 * extra는 30분으로 시작해 다 못 넣으면 10분씩, 60분까지 늘린다.
 * 60분으로도 모자라면 앞으로의 할 일은 그대로 두고, 밀린 것만 하루 60분 안에서 오래된 것부터 넣는다. 남은 것은 leftover로 알린다.
 */
final class CarryPlanner {

	static final int MIN_EXTRA = 30;
	static final int MAX_EXTRA = 60;
	private static final int EXTRA_STEP = 10;

	private CarryPlanner() {
	}

	/** 옮길 수 있는 할 일 하나: 지난주에 못 한 것, 또는 오늘 이후의 안 한 것 */
	static final class Task {
		final long id;
		final String group;      // 순서를 지킬 묶음 (교재·범위 항목, 제안)
		final String subject;
		final LocalDate date;    // 지금 날짜
		final int minutes;

		Task(long id, String group, String subject, LocalDate date, int minutes) {
			this.id = id;
			this.group = group;
			this.subject = subject;
			this.date = date;
			this.minutes = minutes;
		}
	}

	/** 하루. minutes 공부 시간(쉬는 날은 0), fixed 옮기지 않는 할 일의 분, subjects 원래 할 일이 있던 과목 */
	static final class Day {
		final LocalDate date;
		final int minutes;
		int fixed;
		final Set<String> subjects = new TreeSet<>();

		Day(LocalDate date, int minutes) {
			this.date = date;
			this.minutes = minutes;
		}
	}

	static final class Result {
		int extra;                                                  // 하루에 더 하는 분 (평균. 하루 최대는 MAX_EXTRA)
		final Map<Long, LocalDate> moved = new LinkedHashMap<>();   // 날짜가 바뀌는 할 일 → 새 날짜
		final List<Task> leftover = new ArrayList<>();              // 자리가 없어 그대로 두는 할 일
		LocalDate until;                                            // 다 따라잡는 날. 이 뒤로는 원래 일정 그대로
	}

	/**
	 * @param lastDay       과목별 마지막 공부 날 (내신은 시험 전날). 없으면 끝까지
	 * @param sameSubject   true면 그날 원래 있던 과목만 더 넣는다 (내신: 시험 전날에 다른 과목이 끼지 않게)
	 */
	static Result plan(List<Day> days, List<Task> tasks, Map<String, LocalDate> lastDay, boolean sameSubject) {
		for (int extra = MIN_EXTRA; extra <= MAX_EXTRA; extra += EXTRA_STEP) {
			Result r = simulate(days, tasks, lastDay, sameSubject, extra, false);
			if (r.leftover.isEmpty()) return r;
		}
		return simulate(days, tasks, lastDay, sameSubject, MAX_EXTRA, true);
	}

	/** @param keepFuture true면 앞으로의 할 일은 움직이지 않고 밀린 것만 넣는다 */
	private static Result simulate(List<Day> days, List<Task> tasks, Map<String, LocalDate> lastDay, boolean sameSubject,
			int extra, boolean keepFuture) {
		Result r = new Result();
		r.extra = extra;

		Set<LocalDate> future = new HashSet<>();
		for (Day d : days) future.add(d.date);
		List<Task> sorted = new ArrayList<>(tasks);
		sorted.sort(Comparator.comparing((Task t) -> t.date).thenComparingLong(t -> t.id));
		Map<String, Deque<Task>> queues = new LinkedHashMap<>();   // 묶음별 순서
		Map<LocalDate, Integer> before = new HashMap<>();          // 날짜별 원래 분
		for (Task t : sorted) {
			before.merge(t.date, t.minutes, Integer::sum);
			if (!keepFuture || !future.contains(t.date)) queues.computeIfAbsent(t.group, k -> new ArrayDeque<>()).add(t);
		}

		int credit = 0;   // 더 쓸 수 있는 분. 하루에 extra씩 쌓이고, 못 쓴 만큼은 다음 날로 넘긴다 (하루 60분까지)
		for (Day d : days) {
			if (d.minutes > 0) credit = Math.min(MAX_EXTRA, credit + extra);
			int original = d.fixed + before.getOrDefault(d.date, 0);
			// 쉬는 날에는 더 넣지 않는다. 원래 공부 시간을 넘긴 날은 그만큼까지만
			int cap = d.minutes > 0 ? Math.max(d.minutes + credit, original) : original;
			int load = keepFuture ? original : d.fixed;
			// 이날까지 할 것이 60분 안에 다 들어가면 한 번에 끝낸다. 조금 남은 것이 하루씩 계속 밀리지 않게
			int pending = 0;
			for (Deque<Task> q : queues.values()) {
				for (Task t : q) if (!t.date.isAfter(d.date)) pending += t.minutes;
			}
			if (d.minutes > 0 && load + pending <= d.minutes + MAX_EXTRA) cap = Math.max(cap, d.minutes + MAX_EXTRA);
			while (true) {
				Task best = null;   // 이날까지 해야 할 것 중 가장 오래된 것
				for (Deque<Task> q : queues.values()) {
					Task t = q.peek();
					if (t == null || t.date.isAfter(d.date)) continue;
					// 하루 시간보다 긴 할 일은 빈 날에 혼자 넣는다 (안 그러면 그 묶음이 끝까지 막힌다)
					if (load + t.minutes > cap && !(load == 0 && d.minutes > 0)) continue;
					LocalDate last = lastDay.get(t.subject);
					if (last != null && d.date.isAfter(last)) continue;
					if (sameSubject && !d.subjects.isEmpty() && !d.subjects.contains(t.subject)) continue;
					if (best == null || t.date.isBefore(best.date) || (t.date.isEqual(best.date) && t.id < best.id)) best = t;
				}
				if (best == null) break;
				place(r, queues.get(best.group).poll(), d.date);
				load += best.minutes;
			}
			if (d.minutes > 0) credit = Math.max(0, credit - Math.max(0, load - d.minutes));
		}
		for (Deque<Task> q : queues.values()) r.leftover.addAll(q);
		return r;
	}

	private static void place(Result r, Task t, LocalDate date) {
		if (t.date.isEqual(date)) return;
		r.moved.put(t.id, date);
		if (r.until == null || date.isAfter(r.until)) r.until = date;
	}
}
