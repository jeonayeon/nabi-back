package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 플랜 구조(요일별 시간 · 쉬는 날 · 과목 비율)를 고쳤을 때 남은 할 일의 시간과 날짜를 다시 맞춘다
 * (DB를 쓰지 않는다. 저장은 PlanEditServiceImpl)
 *
 * - 비율: 할 일 시간을 새 비율/지금 비율로 늘이거나 줄인다. 그날 쓰던 시간을 넘기지 않게 맞춘다
 * - 날짜: 쉬는 날이 됐거나 시간이 넘치는 날의 할 일만 옮긴다. 같은 주의 가까운 날이 먼저고, 없으면 다른 주
 * - 같은 교재·범위는 순서를 지킨다. 요일이 정해진 인강은 시간을 바꾸지 않고, 되도록 옮기지 않는다
 * - 넣을 자리가 없으면 쉬는 날의 할 일은 같은 주에서 가장 덜 넘치게 되는 날에 넣고(한 날에 몰리지 않게), 나머지는 그대로 둔다
 */
final class StructurePlanner {

	static final int MIN_MINUTES = 5;

	private StructurePlanner() {
	}

	/** 다시 맞출 수 있는 할 일 하나 */
	static final class Task {
		final long id;
		final String group;       // 순서를 지킬 묶음 (교재·범위 항목, 제안)
		final String subject;
		final boolean lecture;    // 요일이 정해진 인강
		final boolean scalable;   // 비율에 따라 시간을 바꾸는 할 일 (제안은 바꾸지 않는다)
		LocalDate date;
		int minutes;

		Task(long id, String group, String subject, boolean lecture, boolean scalable, LocalDate date, int minutes) {
			this.id = id;
			this.group = group;
			this.subject = subject;
			this.lecture = lecture;
			this.scalable = scalable;
			this.date = date;
			this.minutes = minutes;
		}
	}

	/** 하루. oldMinutes 고치기 전 공부 시간, minutes 고친 뒤 공부 시간(쉬는 날은 0), fixed 건드리지 않는 할 일의 분 */
	static final class Day {
		final LocalDate date;
		final int oldMinutes;
		final int minutes;
		int fixed;
		Set<String> only;         // 이 과목만 넣을 수 있는 날 (내신 시험 전날). 없으면 null
		boolean closed;           // 다른 날의 할 일을 새로 넣지 않는 날 (학생이 할 일을 뒤로 미룬 오늘)

		private int cap;          // 이만큼까지 넣는다
		private int load;

		Day(LocalDate date, int oldMinutes, int minutes) {
			this.date = date;
			this.oldMinutes = oldMinutes;
			this.minutes = minutes;
		}
	}

	/**
	 * tasks의 date, minutes를 바꾼다
	 * @param ratio    과목 → {지금 비율, 새 비율}. 안 바뀐 과목은 없어도 된다
	 * @param lastDay  과목 → 마지막 공부 날 (내신은 시험 전날). 없으면 끝까지
	 */
	static void plan(List<Day> days, List<Task> tasks, Map<String, int[]> ratio, Map<String, LocalDate> lastDay) {
		Map<LocalDate, Day> byDate = new LinkedHashMap<>();
		for (Day d : days) {
			d.load = d.fixed;
			byDate.put(d.date, d);
		}
		Map<LocalDate, List<Task>> tasksOn = new HashMap<>();
		Map<String, List<Task>> groups = new LinkedHashMap<>();
		List<Task> sorted = new ArrayList<>(tasks);
		sorted.sort(Comparator.comparing((Task t) -> t.date).thenComparingLong(t -> t.id));
		for (Task t : sorted) {
			byDate.get(t.date).load += t.minutes;
			tasksOn.computeIfAbsent(t.date, k -> new ArrayList<>()).add(t);
			groups.computeIfAbsent(t.group, k -> new ArrayList<>()).add(t);
		}

		boolean moreTime = false;
		for (Day d : days) {
			if (d.minutes > d.oldMinutes) moreTime = true;
		}
		// 원래 시간을 넘겨 있던 날은, 시간을 줄이지 않았으면 그만큼을 그대로 둔다. 어딘가 시간을 늘렸으면 그쪽으로 덜어 낸다
		for (Day d : days) {
			d.cap = d.minutes == 0 ? 0 : d.minutes < d.oldMinutes || moreTime ? d.minutes : Math.max(d.minutes, d.load);
		}

		for (Day d : days) scale(d, tasksOn.getOrDefault(d.date, List.of()), ratio);

		for (Day d : days) {
			while (d.load > d.cap) {
				if (!moveOne(d, byDate, tasks, groups, lastDay, false)) break;
			}
		}
		// 쉬는 날에 남은 할 일은 자리가 없어도 공부하는 날로 옮긴다
		for (Day d : days) {
			while (d.cap == 0) {
				if (!moveOne(d, byDate, tasks, groups, lastDay, true)) break;
			}
		}
	}

	/** 하루 할 일의 시간을 비율대로 바꾼다. 늘어난 만큼 다른 과목이 줄지 않는 날은 그날 쓰던 시간 안에서만 늘린다 */
	private static void scale(Day d, List<Task> list, Map<String, int[]> ratio) {
		int before = d.load;
		int limit = Math.max(d.oldMinutes, before);
		Map<Task, Double> want = new LinkedHashMap<>();
		double sum = 0;
		for (Task t : list) {
			int[] r = ratio.get(t.subject);
			if (!t.scalable || t.lecture || r == null || r[0] <= 0 || r[0] == r[1]) continue;
			double w = t.minutes * (double) r[1] / r[0];
			want.put(t, w);
			sum += w;
			d.load -= t.minutes;
		}
		if (want.isEmpty()) return;
		double fit = sum > 0 && d.load + sum > limit ? Math.max(0, limit - d.load) / sum : 1;
		for (Map.Entry<Task, Double> e : want.entrySet()) {
			Task t = e.getKey();
			boolean up = ratio.get(t.subject)[1] > ratio.get(t.subject)[0];
			double w = e.getValue() * fit;
			int m = Math.max(MIN_MINUTES, (int) (Math.round(w / 5.0) * 5));
			// 비율을 올린 과목이 도리어 줄거나, 내린 과목이 도리어 늘지 않게
			m = up ? Math.max(t.minutes, m) : Math.min(t.minutes, m);
			t.minutes = m;
			d.load += m;
		}
	}

	/**
	 * d의 할 일 하나를 다른 날로 옮긴다. 묶음 순서를 지키려고, 묶음이 쓰는 날짜에서 d 하나를 새 날로 바꾼 뒤 순서대로 다시 나눠 준다
	 * @param force true면 시간이 넘치는 날에도 넣는다 (같은 주에서 가장 덜 넘치게 되는 날)
	 */
	private static boolean moveOne(Day d, Map<LocalDate, Day> byDate, List<Task> tasks, Map<String, List<Task>> groups,
			Map<String, LocalDate> lastDay, boolean force) {
		long[] bestCost = null;
		Map<Task, LocalDate> best = null;
		for (Task t : tasks) {
			if (!t.date.equals(d.date)) continue;
			for (Day to : byDate.values()) {
				if (to == d || to.minutes == 0 || to.closed) continue;
				LocalDate last = lastDay.get(t.subject);
				if (last != null && to.date.isAfter(last)) continue;
				if (to.only != null && !to.only.contains(t.subject)) continue;

				Map<Task, LocalDate> next = reorder(groups.get(t.group), d.date, to.date);
				Map<LocalDate, Integer> delta = new HashMap<>();
				for (Map.Entry<Task, LocalDate> e : next.entrySet()) {
					delta.merge(e.getKey().date, -e.getKey().minutes, Integer::sum);
					delta.merge(e.getValue(), e.getKey().minutes, Integer::sum);
				}
				if (delta.getOrDefault(d.date, 0) >= 0) continue;
				long over = 0, peak = 0;                // 새로 넘치는 분, 넣은 뒤 가장 많이 넘치는 날의 분
				for (Map.Entry<LocalDate, Integer> e : delta.entrySet()) {
					Day x = byDate.get(e.getKey());
					if (x == d || e.getValue() <= 0) continue;
					long after = Math.max(0, x.load + e.getValue() - x.cap);
					over += after - Math.max(0, x.load - x.cap);
					peak = Math.max(peak, after);
				}
				if (over > 0 && !force) continue;

				long far = Math.abs(ChronoUnit.DAYS.between(d.date, to.date));
				boolean sameWeek = monday(d.date).equals(monday(to.date));
				long after = to.date.isAfter(d.date) ? 0 : 1;
				long[] cost = force
						? new long[] { sameWeek ? 0 : 1, sameWeek ? 0 : far / 7, peak, far, after, -t.id }
						: new long[] { t.lecture ? 1 : 0, sameWeek ? 0 : 1, far, after, -t.id };
				if (bestCost == null || less(cost, bestCost)) {
					bestCost = cost;
					best = next;
				}
			}
		}
		if (best == null) return false;
		for (Map.Entry<Task, LocalDate> e : best.entrySet()) {
			byDate.get(e.getKey().date).load -= e.getKey().minutes;
			byDate.get(e.getValue()).load += e.getKey().minutes;
		}
		for (Map.Entry<Task, LocalDate> e : best.entrySet()) e.getKey().date = e.getValue();
		return true;
	}

	/** 묶음의 날짜 중 from 하나를 to로 바꾸고, 원래 순서대로 다시 나눴을 때 날짜가 바뀌는 할 일들 */
	private static Map<Task, LocalDate> reorder(List<Task> group, LocalDate from, LocalDate to) {
		List<LocalDate> dates = new ArrayList<>();
		for (Task t : group) dates.add(t.date);
		dates.remove(from);
		dates.add(to);
		dates.sort(Comparator.naturalOrder());
		Map<Task, LocalDate> out = new LinkedHashMap<>();
		for (int i = 0; i < group.size(); i++) {
			if (!group.get(i).date.equals(dates.get(i))) out.put(group.get(i), dates.get(i));
		}
		return out;
	}

	private static LocalDate monday(LocalDate d) {
		return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	private static boolean less(long[] a, long[] b) {
		for (int i = 0; i < a.length; i++) {
			if (a[i] != b[i]) return a[i] < b[i];
		}
		return false;
	}
}
