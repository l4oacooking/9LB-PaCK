package dev.season.arena;

import java.util.ArrayList;
import java.util.List;

/** When and how far the border closes in, so that a match always ends. */
final class Shrink {
	/** @param at tick of the round in which it starts to move @param radius where it stops @param ticks how long it moves */
	record Step(int at, double radius, int ticks) { int end() { return at + ticks; } }

	private final List<Step> steps = new ArrayList<>();

	/**
	 * @param calm ticks before the first step
	 * @param end tick at which the border has its smallest size
	 * @param radius where it stands at first
	 * @param last its smallest size
	 * @param n number of steps; half of the time it moves, half of the time it rests
	 */
	Shrink(int calm, int end, double radius, double last, int n) {
		double each = (end - calm) / (double) n;
		for (int i = 1; i <= n; i++) {
			// Every step takes away the same share of what is left, so it gets tight quickly at first and stays exciting later.
			double to = radius * Math.pow(last / radius, i / (double) n);
			int at = calm + (int) Math.round((i - 1) * each + (i == n ? 0 : each / 2)), stop = calm + (int) Math.round(i * each);
			steps.add(new Step(at, to, Math.max(1, stop - at)));
		}
	}

	private Shrink() {}

	/**
	 * For a border that starts wherever people happen to be. However wide that is, everybody can walk ahead of it.
	 * @param calm ticks before the first step @param end not before this tick it has its smallest size @param speed the most blocks per second it moves @param rest the least ticks between two steps
	 */
	static Shrink walked(int calm, int end, double radius, double last, int n, double speed, int rest) {
		Shrink s = new Shrink();
		double[] to = new double[n + 1];
		int[] moves = new int[n + 1];
		int moving = 0;
		for (int i = 0; i <= n; i++) {
			to[i] = radius * Math.pow(last / radius, i / (double) n);
			if (i > 0) moving += moves[i] = Math.max(10 * 20, (int) Math.ceil((to[i - 1] - to[i]) / speed * 20));
		}
		int still = n < 2 ? 0 : Math.max(rest, (end - calm - moving) / (n - 1)), at = calm;
		for (int i = 1; i <= n; i++) { s.steps.add(new Step(at, to[i], moves[i])); at += moves[i] + still; }
		return s;
	}

	/** When it has its smallest size. */
	int end() { return steps.getLast().end(); }
	List<Step> steps() { return steps; }
	/** The step that starts in this tick, or null. */
	Step at(int time) { for (Step s : steps) if (s.at == time) return s; return null; }
	/** Ticks until the border moves again, 0 while it moves, -1 if it does not move any more. */
	int until(int time) {
		for (Step s : steps) { if (time < s.at) return s.at - time; if (time < s.end()) return 0; }
		return -1;
	}
}
