package dev.season.bank;

/**
 * The bank's price: {@code usual / (1 + (sold / depth)^2)} for one piece. Selling many goes down the curve piece by piece.
 * Sums are in millionths of a dollar, rounded for every single piece, so it makes no difference how a sale is split.
 */
public final class Curve {
	public static final long DOLLAR = 1_000_000;
	/** Game days a sale counts fully, and after how many it is forgotten. */
	public static final double FULL_DAYS = 2, GONE_DAYS = 5;

	private Curve() {}

	/** How much of a sale still counts after so many game days: 1 for two days, then in a straight line to 0 at five. */
	public static double weight(double days) { return Math.clamp((GONE_DAYS - days) / (GONE_DAYS - FULL_DAYS), 0, 1); }

	/** The part of the usual price that is paid now, from 1 down to 0. */
	public static double part(double sold, double depth) { double x = sold / depth; return 1 / (1 + x * x); }

	/** What {@code pieces} pieces bring, one after the other, in millionths of a dollar. */
	public static long worth(double piecePrice, double depth, double sold, long pieces) {
		double top = piecePrice * DOLLAR;
		long sum = 0;
		for (long i = 0; i < pieces; i++) sum += Math.round(top * part(sold + i, depth));
		return sum;
	}

	/** What arrives of a sale: whole dollars, and what is left below a dollar waits for the next one. So selling one by one brings the same as all at once. */
	public record Pay(long dollars, long rest) {}
	public static Pay pay(long worth, long waiting) { long sum = worth + waiting; return new Pay(sum / DOLLAR, sum % DOLLAR); }

	/** How much deeper the bank's pockets are with so many players: made for 4, never less than for 2 or more than for 8. */
	public static double crowd(int players) { return Math.clamp(players, 2, 8) / 4.0; }
}
