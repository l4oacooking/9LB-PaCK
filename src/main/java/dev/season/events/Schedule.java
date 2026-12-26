package dev.season.events;

/** When the next surprise comes, and which one. No Minecraft in here, so it can be tested. */
final class Schedule {
	static final long DAY = 24_000;
	private static final String[] KINDS = {"crash", "cart", "fishing"};
	private static final double[] OFTEN = {3, 3, 2};

	private Schedule() {}

	/** 3 to 5 game days. @param random 0 to 1 */
	static long gap(double random) { return 3 * DAY + Math.round(random * 2 * DAY); }

	/** Alone it is no race. @param playing who is online and not in a tournament @param outside how many of them are in the overworld, where it all happens */
	static boolean enough(int playing, int outside) { return playing >= 2 && outside > 0; }

	/** Never the same one twice in a row. The full moon is not in here, it comes when the moon is full. */
	static String pick(String last, double random) {
		double all = 0;
		for (int i = 0; i < KINDS.length; i++) if (!KINDS[i].equals(last)) all += OFTEN[i];
		double at = random * all;
		String chosen = "";
		for (int i = 0; i < KINDS.length; i++) {
			if (KINDS[i].equals(last)) continue;
			chosen = KINDS[i];
			if ((at -= OFTEN[i]) < 0) break;
		}
		return chosen;
	}

	/** Whether this night becomes the night of the full moon: only a real full moon counts, and not right after another surprise. */
	static boolean moonNight(long timeOfWorld, long sinceLast, double random) { return dusk(timeOfWorld) && timeOfWorld / DAY > 0 && timeOfWorld / DAY % 8 == 0 && sinceLast >= DAY && random < .7; }
	static boolean dusk(long timeOfWorld) { long t = timeOfWorld % DAY; return t >= 13_000 && t < 13_200; }
	static boolean night(long timeOfWorld) { long t = timeOfWorld % DAY; return t >= 13_000 && t < 23_000; }
}
