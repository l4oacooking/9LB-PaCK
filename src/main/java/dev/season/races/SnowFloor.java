package dev.season.races;

/** The floors of spleef: round, three of them, and after a while they get smaller from the outside, so that no match takes forever. */
final class SnowFloor {
	static final int FLOORS = 3, GAP = 7;
	/** When the first ring breaks away, how long until the next one, and what is always left. */
	static final int CALM = 100 * 20, EVERY = 9 * 20, LEAST = 3;

	private SnowFloor() {}

	/** Bigger for more players. */
	static int radius(int players) { return 10 + Math.min(12, Math.max(2, players)); }
	static boolean inside(int x, int z, double radius) { return x * x + z * z <= (radius + 0.3) * (radius + 0.3); }

	/** How far the floors still reach at this time. */
	static int reach(int full, int time) { return time < CALM ? full : Math.max(LEAST, full - 1 - (time - CALM) / EVERY); }

	/** A quiet pattern of rings and spokes, so one can see from above which floor is which. */
	static boolean light(int x, int z, int floor) {
		int ring = (int) Math.round(Math.sqrt(x * x + z * z));
		return ring % 5 == floor + 1 || (floor == 1 ? Math.abs(x) == Math.abs(z) : floor == 2 ? x == 0 || z == 0 : false) && ring > 2;
	}
}
