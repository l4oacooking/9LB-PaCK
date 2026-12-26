package dev.season.bank;

/** How rich somebody is, told roughly. An exact sum that falls by $2,000 on the day somebody puts $2,000 on a head without a name gives the name away. */
public final class Riches {
	private Riches() {}

	/** The step somebody has reached: 100, 200, 500, 1,000, 2,000, 5,000 and so on. 0 = less than 100. */
	public static long step(long wealth) {
		if (wealth < 100) return 0;
		long one = 100;
		while (wealth / 10 >= one) one *= 10;
		return wealth >= 5 * one ? 5 * one : wealth >= 2 * one ? 2 * one : one;
	}
}
