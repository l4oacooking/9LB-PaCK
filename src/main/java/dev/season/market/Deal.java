package dev.season.market;

/** The sums of a stall, without the game: goods are sold in packs of {@code amount} pieces for {@code price} dollars each. */
public record Deal(int amount, long price) {
	public static final long MOST = 1_000_000_000L;
	public static final Deal NONE = new Deal(1, 0);

	/** How a buy ends: {@code problem} is null if it is fine. */
	public record Sum(int packs, int pieces, long total, String problem) {}

	/** @param slots 27 @param stack how many of the goods fit into one slot */
	public static String problem(long amount, long price, int slots, int stack) {
		if (amount < 1) return "A pack needs at least 1 piece.";
		if (amount > (long) slots * stack) return "At most " + slots * stack + " pieces in a pack.";
		if (price < 1) return "The price has to be at least $1.";
		if (price > MOST) return "Nobody has that much money.";
		return null;
	}

	public boolean set() { return price > 0 && amount > 0; }
	public int packs(int stock) { return set() ? stock / amount : 0; }
	public double each() { return set() ? (double) price / amount : 0; }

	/** As many packs as there are, as the buyer can pay for and as they have room for. */
	public int most(int stock, long money, int room) {
		return set() ? (int) Math.min(packs(stock), Math.min(money / price, room / amount)) : 0;
	}

	/** Checks a wish to buy. Every number may come from a player's game, so none is trusted. */
	public Sum buy(int packs, int stock, long money, int room) {
		if (!set()) return no("The owner has not set a price yet.");
		if (packs < 1) return no("Pick how many you want.");
		if (packs(stock) == 0) return no("Sold out.");
		if (packs > packs(stock)) return no(packs(stock) == 1 ? "There is only 1 pack left." : "There are only " + packs(stock) + " packs left.");
		// Both fit easily: packs is at most a full stall now, and the price has a limit.
		long total = price * packs;
		int pieces = amount * packs;
		if (total > money) return no("You need $" + String.format(java.util.Locale.ROOT, "%,d", total) + ", you have $" + String.format(java.util.Locale.ROOT, "%,d", money) + ".");
		if (pieces > room) return no(room / amount == 0 ? "You have no room for it in your pockets." : "You only have room for " + room / amount + (room / amount == 1 ? " pack." : " packs."));
		return new Sum(packs, pieces, total, null);
	}
	private static Sum no(String why) { return new Sum(0, 0, 0, why); }

	/** How many things lie on the stall: one per pack, up to {@code places}, and never none while there is something to buy. */
	public int shown(int stock, int places) { return Math.min(places, packs(stock)); }
}
