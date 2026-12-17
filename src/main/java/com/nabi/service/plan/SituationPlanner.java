package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 플랜 수정하기의 상황 버튼이 쓰는 날짜 계산 (DB를 쓰지 않는다. 저장은 PlanEditServiceImpl)
 *
 * - 빈 시간에만 넣는다. 빈 시간 = 그날 공부 시간 - 이미 있는 할 일. 쉬는 날은 빈 시간이 없다
 * - extra를 주면 공부하는 날마다 그만큼까지 넘겨도 된다
 * - 밀렸어요(catchUp)만 예외다. 매일 조금씩 더 하면서 앞으로의 할 일까지 순서대로 다시 넣는다
 */
final class SituationPlanner {

	static final int EXTRA = 30;                     // 빈 시간이 모자랄 때 하루에 더 할 수 있는 분
	private static final int MIN_SLOT = 15;          // 새 범위의 할 일 하나는 15분부터
	private static final int SMALL_START = 30;       // 쪽 · 강처럼 작은 단위는 하루 30분씩부터
	private static final int BIG_START = 60;         // 단원처럼 큰 단위는 하루 60분씩부터
	private static final int DAY_LIMIT = 720;
	private static final int[] PACES = { 15, 30, 60, 90, 120, 180, 240 };   // 밀린 것을 따라잡으려고 하루에 더 하는 분
	private static final int PACE_COUNT = 3;         // 화면에서 고르게 할 개수

	private SituationPlanner() {
	}

	static final class Task {
		final long id;
		final String group;       // 순서를 지킬 묶음 (교재·범위 항목, 제안)
		final String subject;
		final boolean fixedOrder; // 요일이 정해진 인강처럼, 뒤의 할 일과 날짜를 바꾸면 안 되는 것
		LocalDate date;
		final int minutes;

		Task(long id, String group, String subject, boolean fixedOrder, LocalDate date, int minutes) {
			this.id = id;
			this.group = group;
			this.subject = subject;
			this.fixedOrder = fixedOrder;
			this.date = date;
			this.minutes = minutes;
		}
	}

	/** 할 일을 넣을 수 있는 하루. load는 이미 있는 할 일의 분 */
	static final class Day {
		final LocalDate date;
		final int minutes;
		int load;
		boolean closed;           // 방금 비운 오늘. 다른 할 일로 다시 채우지 않는다
		Set<String> only;         // 이 과목만 넣을 수 있는 날 (내신 시험 전날). 없으면 null

		Day(LocalDate date, int minutes) {
			this.date = date;
			this.minutes = minutes;
		}

		Day copy() {
			Day d = new Day(date, minutes);
			d.load = load;
			d.only = only;
			d.closed = closed;
			return d;
		}

		int free(int extra) {
			return minutes == 0 ? 0 : Math.max(0, minutes + extra - load);
		}

		boolean open(String subject, LocalDate last) {
			return minutes > 0 && (last == null || !date.isAfter(last)) && (only == null || only.contains(subject));
		}
	}

	static final class Placed {
		final Map<Long, LocalDate> moved = new LinkedHashMap<>();   // 날짜가 바뀌는 할 일 → 새 날짜
		final List<Long> left = new ArrayList<>();                  // 자리가 없어 그대로 두는 할 일
	}

	/** 밀린 할 일을 따라잡는 방법 하나 */
	static final class CatchUp {
		int per;                                           // 하루에 더 하는 분
		final Map<Long, LocalDate> moved = new LinkedHashMap<>();
		final List<Long> left = new ArrayList<>();         // 끝까지 다 따라잡을 수 없어 그대로 두는 할 일
		int most;                                          // 가장 많이 늘어나는 날의 분
		int over;                                          // 늘어나서 공부 시간을 넘기는 날 수
	}

	/**
	 * 밀린 할 일(pick)을 매일 조금씩 더 하면서 따라잡는다. 하루에 더 하는 시간을 달리한 방법을 적은 것부터 세 개까지 돌려준다
	 * - 같은 교재는 원래 순서를 지킨다 (전에 날짜를 옮겨 순서가 어긋나 있었으면 그것도 바로잡는다). 날마다 하던 개수만큼 앞에서부터 다시 채우고, 더 하는 시간에 밀린 것을 하나씩 더 넣는다
	 * - 다 따라잡은 교재는 그 뒤의 할 일이 원래 날짜 그대로다
	 * @param tasks  pick과 앞으로의 할 일 (복습 · 직접 넣은 것 · 방금 날짜를 정한 것은 뺀다)
	 * @param review 묶음 → 첫 복습 날. 되도록 그 전에 따라잡는다
	 */
	static List<CatchUp> catchUp(List<Day> days, List<Task> tasks, Set<Long> pick, Map<String, LocalDate> lastDay, Map<String, LocalDate> review) {
		List<CatchUp> list = new ArrayList<>();
		// 시험이 끝난 과목처럼 넣을 날이 아예 없는 것은 먼저 뺀다
		List<Task> picked = new ArrayList<>();
		Set<Long> none = new HashSet<>();
		for (Task t : tasks) {
			if (!pick.contains(t.id)) continue;
			boolean can = false;
			for (Day d : days) if (!d.closed && d.open(t.subject, lastDay.get(t.subject))) can = true;
			if (can) picked.add(t);
			else none.add(t.id);
		}
		if (picked.isEmpty()) return list;
		for (boolean strict : new boolean[] { true, false }) {
			for (int per : PACES) {
				CatchUp c = run(days, tasks, pick, lastDay, review, per, strict, none);
				if (c == null || (!list.isEmpty() && list.get(list.size() - 1).moved.equals(c.moved))) continue;
				list.add(c);
				if (list.size() == PACE_COUNT) return list;
			}
			if (!list.isEmpty()) return list;
		}
		// 하루에 가장 많이 더 해도 안 되면, 오래된 것부터 되는 만큼만 넣는다. 못 넣은 것이 있는 교재는 그 뒤의 밀린 것도 남긴다
		picked.sort(Comparator.comparing((Task t) -> t.date).thenComparingLong(t -> t.id));
		Set<Long> skip = new HashSet<>(none);
		for (Task t : picked) skip.add(t.id);
		Set<String> full = new HashSet<>();
		CatchUp best = null;
		for (Task t : picked) {
			if (full.contains(t.group)) continue;
			skip.remove(t.id);
			CatchUp c = run(days, tasks, pick, lastDay, review, PACES[PACES.length - 1], false, skip);
			if (c != null) {
				best = c;
				continue;
			}
			skip.add(t.id);
			full.add(t.group);
		}
		if (best != null) list.add(best);
		return list;
	}

	/** 따라잡는 동안의 교재(묶음) 하나 */
	private static final class Line {
		final List<Task> byDate = new ArrayList<>();       // 원래 날짜 순서
		final List<Task> wait = new ArrayList<>();         // 아직 날짜를 정하지 않은 것. 교재의 순서(id는 플랜을 만들 때 순서대로 붙는다)
		final Set<Long> done = new HashSet<>();
		int due;                                           // 원래대로면 오늘까지 했어야 하는 개수

		int behind() {
			return due - done.size();
		}

		/** 지금까지 한 것이 원래 계획과 똑같은지. 그러면 그 뒤는 원래 날짜를 그대로 쓴다 */
		boolean same() {
			if (behind() != 0) return false;
			for (int i = 0; i < due; i++) if (!done.contains(byDate.get(i).id)) return false;
			return true;
		}

		int behindMinutes() {
			int sum = 0;
			for (int i = 0; i < behind(); i++) sum += wait.get(i).minutes;
			return sum;
		}
	}

	/** 하루에 per분씩 더 할 때. 마지막 날까지 다 못 넣으면 null. strict면 첫 복습 전에 따라잡고, 요일이 정해진 인강은 그 요일에만 넣는다 */
	private static CatchUp run(List<Day> days, List<Task> tasks, Set<Long> pick, Map<String, LocalDate> lastDay, Map<String, LocalDate> review,
			int per, boolean strict, Set<Long> skip) {
		Map<String, Line> lines = new LinkedHashMap<>();
		for (Task t : tasks) if (!skip.contains(t.id)) lines.computeIfAbsent(t.group, k -> new Line()).byDate.add(t);
		for (Line line : lines.values()) {
			line.byDate.sort(Comparator.comparing((Task t) -> t.date).thenComparingLong(t -> t.id));
			line.wait.addAll(line.byDate);
			line.wait.sort(Comparator.comparingLong(t -> t.id));
			for (Task t : line.byDate) if (pick.contains(t.id)) line.due++;
		}
		CatchUp out = new CatchUp();
		out.per = per;
		out.left.addAll(skip);
		int credit = 0;                                    // 아직 안 쓴 더 하는 시간. 긴 할 일은 며칠 모아서 넣는다
		for (Day day : days) {
			boolean study = day.minutes > 0 && !day.closed;
			if (study) {
				int next = per;                            // 다음에 넣을 할 일 하나만큼까지만 모은다
				for (Line line : lines.values()) if (line.behind() > 0) next = Math.max(next, line.wait.get(0).minutes);
				credit = Math.min(credit + per, next);
			}
			int used = day.load;
			int limit = day.load + (study ? credit : 0);
			List<Line> more = new ArrayList<>();
			for (Map.Entry<String, Line> e : lines.entrySet()) {
				Line line = e.getValue();
				if (line.wait.isEmpty()) continue;
				LocalDate rest = review.get(e.getKey());
				if (strict && rest != null && !day.date.isBefore(rest) && line.behind() > 0) return null;
				boolean same = line.same();
				List<Task> slots = new ArrayList<>();
				while (line.due < line.byDate.size() && line.byDate.get(line.due).date.equals(day.date)) slots.add(line.byDate.get(line.due++));
				if (same) {                                // 밀리지 않았거나 다 따라잡은 교재
					for (Task t : slots) put(out, line, t, day.date);
					continue;
				}
				Task first = line.wait.get(0);
				boolean open = study && day.open(first.subject, lastDay.get(first.subject));
				for (Task slot : slots) {
					Task t = line.wait.get(0);
					if (open && used - slot.minutes + t.minutes <= limit) {
						used += t.minutes - slot.minutes;
						put(out, line, t, day.date);
					} else {
						used -= slot.minutes;
					}
				}
				if (open && !(strict && first.fixedOrder && slots.isEmpty())) more.add(line);
			}
			// 남은 시간에는 가장 많이 밀린 교재부터 하나씩 더 넣는다
			while (true) {
				Line best = null;
				int most = 0;
				for (Line line : more) {
					int wait = line.behindMinutes();
					if (wait > most && used + line.wait.get(0).minutes <= limit) {
						most = wait;
						best = line;
					}
				}
				if (best == null) break;
				used += best.wait.get(0).minutes;
				put(out, best, best.wait.get(0), day.date);
			}
			int added = used - day.load;
			if (study) credit -= added;
			out.most = Math.max(out.most, added);
			if (added > 0 && used > day.minutes) out.over++;
		}
		for (Line line : lines.values()) if (!line.wait.isEmpty()) return null;
		return out;
	}

	private static void put(CatchUp out, Line line, Task t, LocalDate day) {
		line.wait.remove(t);
		line.done.add(t.id);
		if (!day.equals(t.date)) out.moved.put(t.id, day);
	}

	/**
	 * 고른 할 일(pick)을 days 안의 가장 가까운 빈 시간에 넣는다. 먼저 빈 시간만 쓰고, 남은 것만 extra를 써서 넣는다
	 * - 같은 교재의 순서를 지키려고 뒤의 할 일과 날짜를 바꾼다 (하루 할 일의 개수는 그대로). 요일이 정해진 인강은 pick끼리만
	 * - 쉬는 날(방금 쉬는 날로 바꾼 날)에는 새로 넣지 않는다. 거기 있던 같은 교재의 할 일은, 그대로 두면 순서가
	 *   어긋나는 것만 공부하는 날로 함께 옮긴다. 나머지는 쉬는 날을 저장할 때 StructurePlanner가 옮긴다
	 * @param tasks 움직일 수 있는 할 일. pick과, 날짜를 바꿔 줄 앞으로의 할 일
	 */
	static Placed place(List<Day> days, List<Task> tasks, Set<Long> pick, Map<String, LocalDate> lastDay, int extra) {
		Map<LocalDate, Day> byDate = new LinkedHashMap<>();
		for (Day d : days) byDate.put(d.date, d.copy());
		List<Task> sorted = new ArrayList<>(tasks);
		sorted.sort(Comparator.comparing((Task t) -> t.date).thenComparingLong(t -> t.id));
		Map<Long, LocalDate> now = new HashMap<>();
		Map<String, List<Task>> groups = new LinkedHashMap<>();
		List<Task> wait = new ArrayList<>();
		List<Task> onOff = new ArrayList<>();               // 쉬는 날에 있어 날짜를 나눠 갖지 않는 할 일
		for (Task t : sorted) {
			groups.computeIfAbsent(t.group, k -> new ArrayList<>()).add(t);
			Day d = byDate.get(t.date);
			if (pick.contains(t.id)) wait.add(t);
			else if (!t.fixedOrder && d != null && d.minutes == 0) onOff.add(t);
			else now.put(t.id, t.date);
		}
		for (int more : extra > 0 ? new int[] { 0, extra } : new int[] { 0 }) {
			List<Task> left = new ArrayList<>();
			for (Task t : wait) {
				if (!putOne(t, byDate, groups.get(t.group), now, lastDay.get(t.subject), pick, more, !t.fixedOrder)) left.add(t);
			}
			wait = left;
		}
		// 앞 순서의 할 일이 더 뒤로 간 것만 옮긴다. 옮기면서 또 어긋날 수 있어 없을 때까지 본다
		for (boolean again = true; again;) {
			again = false;
			for (Task t : new ArrayList<>(onOff)) {
				if (!passedBy(t, groups.get(t.group), now)) continue;
				onOff.remove(t);
				again = true;
				for (int more : extra > 0 ? new int[] { 0, extra } : new int[] { 0 }) {
					if (putOne(t, byDate, groups.get(t.group), now, lastDay.get(t.subject), pick, more, true)) break;
				}
			}
		}
		Placed out = new Placed();
		for (Task t : sorted) {
			LocalDate d = now.get(t.id);
			if (d != null && !d.equals(t.date)) out.moved.put(t.id, d);
		}
		for (Task t : wait) out.left.add(t.id);
		return out;
	}

	/** 같은 묶음에서 앞 순서인 할 일이 t보다 뒤 날짜로 갔는지 */
	private static boolean passedBy(Task t, List<Task> group, Map<Long, LocalDate> now) {
		for (Task g : group) {
			if (g == t) return false;
			LocalDate d = now.get(g.id);
			if (d != null && d.isAfter(t.date)) return true;
		}
		return false;
	}

	private static boolean putOne(Task t, Map<LocalDate, Day> byDate, List<Task> group, Map<Long, LocalDate> now, LocalDate last,
			Set<Long> pick, int extra, boolean keepOrder) {
		// 날짜를 나눠 가질 할 일들 (원래 순서). keepOrder가 아니면 이번에 함께 넣는 것(pick)끼리만 순서를 지킨다
		List<Task> line = new ArrayList<>();
		for (Task g : group) {
			LocalDate d = now.get(g.id);
			if (g == t || ((keepOrder || pick.contains(g.id)) && d != null && byDate.containsKey(d))) line.add(g);
		}
		for (Day to : byDate.values()) {
			if (!to.open(t.subject, last)) continue;
			List<LocalDate> dates = new ArrayList<>();
			for (Task g : line) dates.add(g == t ? to.date : now.get(g.id));
			dates.sort(Comparator.naturalOrder());
			Map<LocalDate, Integer> delta = new HashMap<>();
			for (int i = 0; i < line.size(); i++) {
				Task g = line.get(i);
				if (g != t) delta.merge(now.get(g.id), -g.minutes, Integer::sum);
				delta.merge(dates.get(i), g.minutes, Integer::sum);
			}
			boolean fits = true;
			for (Map.Entry<LocalDate, Integer> e : delta.entrySet()) {
				if (e.getValue() > 0 && e.getValue() > byDate.get(e.getKey()).free(extra)) fits = false;
			}
			if (!fits) continue;
			for (Map.Entry<LocalDate, Integer> e : delta.entrySet()) byDate.get(e.getKey()).load += e.getValue();
			for (int i = 0; i < line.size(); i++) now.put(line.get(i).id, dates.get(i));
			return true;
		}
		return false;
	}

	/** 새 범위에서 하루에 할 만큼. part/parts는 큰 단위 하나를 며칠에 나눌 때 몇 번째인지 */
	static final class Chunk {
		final LocalDate date;
		final int from;
		final int to;
		final int minutes;
		int part = 1;
		int parts = 1;

		Chunk(LocalDate date, int from, int to, int minutes) {
			this.date = date;
			this.from = from;
			this.to = to;
			this.minutes = minutes;
		}
	}

	static final class Filled {
		final List<Chunk> chunks = new ArrayList<>();
		int next;                                          // 못 넣은 첫 번호. 다 넣었으면 to + 1
	}

	/**
	 * 새 범위 from ~ to를 빈 시간에 앞에서부터 나눠 넣는다. 하루에 조금씩으로 시작해, 다 못 넣으면 하루 분량을 늘린다
	 * @param per   하나(한 쪽, 한 강, 한 단원)에 드는 분
	 * @param split 하나를 며칠에 나눠 해도 되는지 (단원 · 과). 쪽 · 강 · 회는 나누지 않는다
	 */
	static Filled fill(List<Day> days, String subject, LocalDate start, LocalDate last, int from, int to, int per, boolean split,
			int extra) {
		Filled best = null;
		for (int cap = split ? BIG_START : Math.max(SMALL_START, up5(per)); cap <= DAY_LIMIT; cap += 5) {
			Filled f = split ? fillBig(days, subject, start, last, from, to, per, extra, cap)
					: fillSmall(days, subject, start, last, from, to, per, extra, cap);
			if (best == null || f.next > best.next) best = f;
			if (f.next > to) break;
		}
		return best;
	}

	private static Filled fillSmall(List<Day> days, String subject, LocalDate start, LocalDate last, int from, int to, int per, int extra, int cap) {
		Filled f = new Filled();
		f.next = from;
		for (Day d : days) {
			if (f.next > to) break;
			if (d.date.isBefore(start) || !d.open(subject, last)) continue;
			int room = Math.min(cap, d.free(extra)) / 5 * 5;
			int left = to - f.next + 1;
			int n = Math.min(left, room / per);            // room이 5의 배수라 n * per를 5분 단위로 올려도 넘지 않는다
			if (n == 0 || (n < left && n * per < MIN_SLOT)) continue;
			f.chunks.add(new Chunk(d.date, f.next, f.next + n - 1, up5(n * per)));
			f.next += n;
		}
		return f;
	}

	private static Filled fillBig(List<Day> days, String subject, LocalDate start, LocalDate last, int from, int to, int per, int extra, int cap) {
		Filled f = new Filled();
		f.next = from;
		List<Chunk> open = new ArrayList<>();              // 지금 단원을 나눠 하는 날들
		int left = up5(per);
		for (Day d : days) {
			if (f.next > to) break;
			if (d.date.isBefore(start) || !d.open(subject, last)) continue;
			int take = Math.min(left, Math.min(cap, d.free(extra)) / 5 * 5);
			if (left - take > 0 && left - take < MIN_SLOT) take -= MIN_SLOT;   // 마지막 날에 5분, 10분만 남지 않게
			if (take < MIN_SLOT) continue;
			open.add(new Chunk(d.date, f.next, f.next, take));
			left -= take;
			if (left > 0) continue;
			for (int i = 0; i < open.size(); i++) {
				open.get(i).part = i + 1;
				open.get(i).parts = open.size();
			}
			f.chunks.addAll(open);
			open.clear();
			left = up5(per);
			f.next++;
		}
		return f;                                          // 끝까지 못 넣은 단원의 조각은 버린다
	}

	private static int up5(int m) {
		return (m + 4) / 5 * 5;
	}
}
