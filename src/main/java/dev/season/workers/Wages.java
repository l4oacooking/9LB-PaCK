package dev.season.workers;

/** What work costs and how long it takes. Dollars and ticks, no Minecraft in here. */
public final class Wages {
	/** Goods never cost less than this many times what the bank pays for them, or people would order and sell in circles. */
	public static final double GOODS_LEAST = 1.8;
	/** Where the haggling for goods starts at normal pace. */
	private static final double GOODS_ASK = 2.5;
	/** What is dug up belongs to the customer, so digging costs at least this many times what it would bring. */
	private static final double DUG_LEAST = 1.2;
	/** For less nobody gets up. */
	public static final long LEAST = 20;
	/** The share of the usual price for the work somebody loves. */
	private static final double LOVED = 0.9;
	/** Longer than this nobody stays away from home. */
	public static final long LONGEST = 10 * 24_000;
	/** Getting ready and tidying up. */
	private static final long WALK = 60 * 20;

	/** @param ask where the haggling starts @param least below this it is never done */
	public record Quote(long ask, long least) {
		/** The price at this share of the asking price. */
		public long at(int share) { return Math.max(least, (long) Math.ceil(ask * (share / 1000.0) - 1e-6)); }
		/** The share at which the price meets the least. */
		public int floor() { return ask <= 0 ? 1000 : (int) Math.min(1000, Math.ceil(least * 1000.0 / ask)); }
	}

	private Wages() {}

	/** What digging one block is worth in dollars: about 25 cents for dirt, 45 for stone. Plants and other things that take no time cost next to nothing. */
	public static double effort(float hardness) { return hardness <= 0 ? 0.02 : 0.15 + 0.2 * Math.min(hardness, 10); }

	/** How long one block takes at normal pace. */
	public static int digTicks(float hardness, Pace pace) { return Math.max(2, (int) Math.round((hardness <= 0 ? 3 : 3 + 4 * Math.min(hardness, 12)) * pace.time)); }

	/** @param effort the sum of {@link #effort} of all blocks @param worth what the bank would pay for all that comes out */
	public static Quote dig(double effort, double worth, Pace pace, boolean loved) {
		long least = Math.max(LEAST, up(worth * DUG_LEAST));
		return new Quote(Math.max(least, up(effort * pace.cost * (loved ? LOVED : 1))), least);
	}

	/** @param worth what one piece brings at the bank, the usual price or the one of the moment, whichever is higher */
	public static Quote goods(double worth, int count, Pace pace, boolean loved) {
		long least = Math.max(LEAST, up(worth * count * GOODS_LEAST));
		return new Quote(Math.max(least, up(worth * count * GOODS_ASK * pace.cost * (loved ? LOVED : 1))), least);
	}

	/** @param seconds for one piece at normal pace */
	public static long goodsTicks(double seconds, int count, Pace pace) { return WALK + Math.round(seconds * 20 * count * pace.time); }

	/** What is paid back when only a part of the work was done: every whole dollar of it, and never more than was paid. */
	public static long refund(long paid, double done, double total) {
		if (paid <= 0 || total <= 0) return 0;
		return Math.clamp((long) Math.floor(paid * (1 - Math.clamp(done / total, 0, 1)) + 1e-6), 0, paid);
	}

	private static long up(double dollars) { return (long) Math.ceil(dollars - 1e-6); }
}
