package dev.season.events;

import java.util.Map;

/** Weights and prices of the fishing hour. */
final class FishScale {
	static final int TIMES = 3;
	static final long DOLLAR = 1_000_000;
	/** The bank has ice for so many fresh fish from each player. Their price does not fall while selling, so without a limit a rod that fishes by itself would earn a small fortune in this hour. */
	static final int ICE = 64;
	/** Grams, smallest and largest. */
	private static final Map<String, int[]> GRAMS = Map.of("cod", new int[] {900, 14_000}, "salmon", new int[] {1_500, 19_000}, "tropical_fish", new int[] {80, 2_200}, "pufferfish", new int[] {300, 6_500});

	private FishScale() {}

	static boolean fish(String kind) { return GRAMS.containsKey(kind); }

	/** Mostly small ones, now and then a monster. @param random 0 to 1 */
	static int grams(String kind, double random) {
		int[] g = GRAMS.getOrDefault(kind, new int[] {500, 3_000});
		return (int) Math.round(g[0] + (g[1] - g[0]) * Math.pow(random, 3.2));
	}

	/** "3.2 kg", "80 g". */
	static String weight(int grams) { return grams < 1000 ? grams + " g" : grams / 1000 + "." + grams % 1000 / 100 + " kg"; }

	/** What {@code count} fish bring that would bring {@code now} dollars each on other days, in millionths of a dollar. */
	static long pay(double now, int count) { return Math.round(TIMES * Math.max(0, now) * DOLLAR) * count; }

	/** How many of {@code count} more fish still fit on the ice, after {@code before} fresh ones in this hour. The others are fish like on any other day. */
	static int iced(int before, int count) { return Math.clamp(ICE - before, 0, Math.max(0, count)); }
}
