package dev.season.jobs;

import java.util.UUID;

/**
 * Somebody wants goods and has put the money aside for them.
 *
 * @param item the item's id
 * @param pay  for all of it; whoever brings a part gets that part of it
 */
public record Order(long id, UUID poster, String item, int count, int delivered, long pay) {
	/** More would not fit into anybody's house, and keeps the sums below far away from overflowing. */
	public static final int MOST = 100_000;

	public int left() { return count - delivered; }

	private long paid(int pieces) { return pay * pieces / count; }

	/** What somebody gets for bringing {@code n} more now. All parts together are always exactly {@link #pay}. */
	public long payFor(int n) { return paid(delivered + n) - paid(delivered); }

	/** The money that is still put aside. */
	public long rest() { return pay - paid(delivered); }

	public Order brought(int n) {
		if (n <= 0 || n > left()) throw new IllegalArgumentException(n + " of " + left());
		return new Order(id, poster, item, count, delivered + n, pay);
	}
}
