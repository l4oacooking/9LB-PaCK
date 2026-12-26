package dev.season.races;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** How far one racer is. It only counts; whether they really came over a plate is worked out by {@link Heat}. */
final class Progress {
	final UUID who;
	private final Course course;
	private final List<Integer> splits = new ArrayList<>();
	private int finish = -1;
	private String out = "";

	Progress(UUID who, Course course) { this.who = who; this.course = course; }

	int passed() { return splits.size(); }
	/** The time at every plate so far. */
	List<Integer> splits() { return List.copyOf(splits); }
	/** Their time, or -1. */
	int finish() { return finish; }
	/** Why this run does not count, or nothing. */
	String out() { return out; }
	/** Neither at the finish nor out. */
	boolean running() { return finish < 0 && out.isEmpty(); }
	int next() { return course.next(passed()); }
	int last() { return course.last(passed()); }
	int lap() { return course.lap(passed()); }

	/** Over the next plate at this time. True if that was the end of the race for them. */
	boolean pass(int time) {
		if (!running()) return false;
		splits.add(time);
		if (course.done(passed())) finish = time;
		return finish >= 0;
	}

	/** @param why one short sentence, never empty */
	void stop(String why) { if (running()) out = why; }

	/** The difference to another run at the plate that was passed last, or null: before the first plate, or if that run went another way. */
	Integer apart(Time other) {
		int n = passed();
		return other == null || n == 0 || other.splits().size() != course.steps() ? null : splits.get(n - 1) - other.splits().get(n - 1);
	}

	Standing standing() { return new Standing(who, passed(), splits.isEmpty() ? 0 : splits.getLast(), finish, !out.isEmpty()); }
}
