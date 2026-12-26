package dev.season.jobs;

import java.util.List;

/**
 * One kind of job the bank can give. No Minecraft in here; {@link Goals} knows what the words mean.
 *
 * @param group  at most two of a group hang on the board at the same time
 * @param bring  goods to hand in, otherwise something to do
 * @param what   goods: item ids or one #tag, with commas. To do: "killed/zombie,husk", "mined/stone", "ore/iron_ore" (without silk touch), "ripe/wheat", "used/oak_sapling", "custom/boat_one_cm", "bred/cow", "place/deep"
 * @param icon   the item shown for it; for goods also the one whose bank price counts
 * @param title  goods: their name ("sand"). To do: the whole sentence with %s for the amount
 * @param each   dollars for one piece, one animal, one block of way; 0 = only the bank's price for the goods counts
 * @param scale  how much the game counts for one, 100 for ways, which it counts in centimetres
 * @param nether only for players who have been there
 */
public record Kind(String id, String group, boolean bring, String what, String icon, String title, String hint, double each, int scale, boolean nether, List<Integer> amounts) {
	/** "2 stacks of sand", "20 cooked cod", "Breed 10 cows". */
	public String text(int amount) {
		if (!bring) return title.formatted(what.startsWith("place/") ? "" + amount / 60 : String.format(java.util.Locale.ROOT, "%,d", amount));
		return count(amount) + title;
	}

	/** "2 stacks of " or "20 ". */
	public static String count(int amount) {
		return amount >= 64 && amount % 64 == 0 ? amount / 64 + (amount == 64 ? " stack of " : " stacks of ") : String.format(java.util.Locale.ROOT, "%,d ", amount);
	}
}
