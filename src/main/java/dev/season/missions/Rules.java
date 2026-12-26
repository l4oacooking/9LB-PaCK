package dev.season.missions;

/** Numbers, chances and angles of the missions, without Minecraft. Times are in ticks of play. */
public final class Rules {
	public static final long SECOND = 20, MINUTE = 60 * SECOND, DAY = 20 * MINUTE;
	/** Running missions are looked at this often. */
	public static final int EVERY = 5;
	/** Time to do a mission. A mission that waits for somebody who never comes back ends after LONGEST. */
	public static final long TIME = DAY, LONGEST = 5 * DAY;
	public static final long FINE = 50, REST = MINUTE;
	/** Ticks after somebody was caught in which a second press costs nothing. */
	public static final int TWICE = 40;
	/** Blocks for the mission key, and how much more the server allows because of the delay on the way. */
	public static final double REACH = 6, SLACK = 1.5;

	private Rules() {}

	/** When the next missions are given: 2 to 4 game days from now. @param chance 0 to 1 */
	public static long next(long now, double chance) { return now + 2 * DAY + Math.round(2 * DAY * chance); }

	/** How many new missions to give now, so that never more than one or two run at once. */
	public static int give(int online, int running) { return online < 2 ? 0 : Math.max(0, (online < 4 ? 1 : 2) - running); }

	/** How likely a player gets one: more and more the longer the last one was ago, but never sure, so that nobody can work out whose turn it is. @param last when their last one ended, below 0 = never had one */
	public static double playerWeight(long now, long last) { double days = last < 0 ? 12 : Math.clamp((double) (now - last) / DAY, 0, 12); return 1 + days * days / 4; }

	/** How likely a kind is. @param ago how many missions of this player lie in between; below 0 = never had it */
	public static double kindWeight(int ago) { return ago < 0 ? 1 : ago < 8 ? .02 : .5; }

	/** Picks a place in the list. The heavier, the more likely; -1 if nothing has any weight. @param chance 0 to 1 */
	public static int pick(double[] weights, double chance) {
		double sum = 0;
		for (double w : weights) sum += Math.max(0, w);
		if (sum <= 0) return -1;
		double at = chance * sum;
		int last = -1;
		for (int i = 0; i < weights.length; i++) {
			if (weights[i] <= 0) continue;
			last = i;
			at -= weights[i];
			if (at < 0) return i;
		}
		return last;
	}

	/** Whether somebody was caught so shortly ago that another press belongs to the same moment: the key is easily pressed twice, and two can press it at once. */
	public static boolean justNow(int caught, int tick) { return tick >= caught && tick - caught < TWICE; }

	/** What catching somebody brings. */
	public static long caughtPay(long pay) { return pay / 2; }
	/** What a wrong press costs: never more than they have. */
	public static long fine(long balance) { return Math.clamp(balance, 0, FINE); }

	/** The angle in degrees between a line of sight and the way to something. */
	public static double angle(double lookX, double lookY, double lookZ, double toX, double toY, double toZ) {
		double a = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ), b = Math.sqrt(toX * toX + toY * toY + toZ * toZ);
		if (a < 1e-6 || b < 1e-6) return 0;
		return Math.toDegrees(Math.acos(Math.clamp((lookX * toX + lookY * toY + lookZ * toZ) / a / b, -1, 1)));
	}

	/** Whether somebody is behind a player, seen from above: more than 100 degrees away from where they look. */
	public static boolean behind(double lookX, double lookZ, double toX, double toZ) { return angle(lookX, 0, lookZ, toX, 0, toZ) > 100 && lookX * lookX + lookZ * lookZ > 1e-6; }

	/** What a check says about this moment: it is being done, nothing happens, or it has to start again. */
	public enum Now { YES, WAIT, BROKEN }

	/** The progress after one more look. */
	public static int progress(int before, Now now, int step, int need) { return now == Now.YES ? Math.min(need, before + step) : now == Now.BROKEN ? 0 : before; }

	/** What pressing the key on a player leads to. */
	public enum Press { NOTHING, RESTING, WRONG, CAUGHT }

	/** @param rest ticks until the key works again @param far blocks between the two @param inHome whether the other one is in the territory of the one who presses */
	public static Press press(long rest, boolean mission, double far, boolean inHome) {
		if (rest > 0) return Press.RESTING;
		return mission && (inHome || far <= 16) ? Press.CAUGHT : Press.WRONG;
	}
}
