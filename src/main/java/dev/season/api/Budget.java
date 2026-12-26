package dev.season.api;

/** How many messages somebody may send: a number at once, and then so many per second. Knows nothing about Minecraft. */
final class Budget {
	static final int MOST = 60, PER_TICK = 1;
	private int left = MOST, last;

	Budget(int tick) { last = tick; }

	/** Whether there is enough left for this at this moment. If so, it is used up. */
	boolean take(int cost, int tick) {
		// A new world in the same program counts from 0 again.
		if (tick < last) left = MOST; else left = (int) Math.min(MOST, left + (long) (tick - last) * PER_TICK);
		last = tick;
		if (cost > left) return false;
		left -= cost;
		return true;
	}
}
