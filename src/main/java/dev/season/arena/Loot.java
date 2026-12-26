package dev.season.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** What lies in the chests of the hunger games. Every chest is worth opening: always something to eat and something to fight or build with. */
final class Loot {
	/** @param good only in the chests in the middle and after the refill */
	record Thing(String item, int min, int max, int weight, boolean good) {}
	record Pick(String item, int count) {}

	static final List<Thing> WEAPONS = List.of(
		new Thing("wooden_sword", 1, 1, 6, false), new Thing("stone_sword", 1, 1, 10, false), new Thing("wooden_axe", 1, 1, 6, false), new Thing("stone_axe", 1, 1, 7, false),
		new Thing("bow", 1, 1, 5, false), new Thing("crossbow", 1, 1, 3, false), new Thing("fishing_rod", 1, 1, 3, false), new Thing("iron_sword", 1, 1, 9, true), new Thing("iron_axe", 1, 1, 4, true),
		new Thing("trident", 1, 1, 1, true), new Thing("diamond_sword", 1, 1, 1, true));
	static final List<Thing> ARMOUR = List.of(
		new Thing("leather_helmet", 1, 1, 8, false), new Thing("leather_chestplate", 1, 1, 8, false), new Thing("leather_leggings", 1, 1, 8, false), new Thing("leather_boots", 1, 1, 8, false),
		new Thing("golden_helmet", 1, 1, 4, false), new Thing("golden_boots", 1, 1, 4, false), new Thing("chainmail_chestplate", 1, 1, 4, false), new Thing("chainmail_leggings", 1, 1, 4, false), new Thing("shield", 1, 1, 6, false),
		new Thing("iron_helmet", 1, 1, 7, true), new Thing("iron_chestplate", 1, 1, 5, true), new Thing("iron_leggings", 1, 1, 5, true), new Thing("iron_boots", 1, 1, 7, true), new Thing("diamond_chestplate", 1, 1, 1, true));
	static final List<Thing> FOOD = List.of(
		new Thing("apple", 1, 3, 8, false), new Thing("bread", 1, 3, 10, false), new Thing("cooked_chicken", 1, 2, 7, false), new Thing("baked_potato", 1, 3, 7, false), new Thing("cookie", 2, 6, 5, false),
		new Thing("cooked_beef", 1, 3, 5, false), new Thing("golden_carrot", 1, 3, 4, true), new Thing("golden_apple", 1, 1, 3, true));
	static final List<Thing> EXTRAS = List.of(
		new Thing("arrow", 3, 8, 12, false), new Thing("oak_planks", 6, 16, 8, false), new Thing("cobblestone", 6, 16, 8, false), new Thing("stick", 2, 5, 5, false), new Thing("torch", 2, 5, 3, false),
		new Thing("string", 1, 3, 3, false), new Thing("flint_and_steel", 1, 1, 3, false), new Thing("water_bucket", 1, 1, 4, false), new Thing("snowball", 4, 10, 4, false), new Thing("iron_ingot", 1, 2, 5, false),
		new Thing("cobweb", 1, 3, 3, false), new Thing("experience_bottle", 1, 4, 2, false), new Thing("ender_pearl", 1, 1, 2, true), new Thing("tnt", 1, 2, 3, true), new Thing("spectral_arrow", 2, 5, 3, true), new Thing("diamond", 1, 1, 2, true));

	private Loot() {}

	/** What is in one chest. */
	static List<Pick> chest(RandomGenerator random, boolean good) {
		List<Pick> out = new ArrayList<>();
		if (good || random.nextInt(100) < 65) out.add(pick(random, WEAPONS, good));
		for (int i = good ? 2 : 1; i > 0; i--) out.add(pick(random, ARMOUR, good));
		for (int i = 1 + random.nextInt(2); i > 0; i--) out.add(pick(random, FOOD, good));
		for (int i = 1 + random.nextInt(good ? 3 : 2); i > 0; i--) out.add(pick(random, EXTRAS, good));
		// A bow without arrows is only a stick.
		if (out.stream().anyMatch(p -> p.item.endsWith("bow")) && out.stream().noneMatch(p -> p.item.endsWith("arrow"))) out.add(new Pick("arrow", 6 + random.nextInt(6)));
		return out;
	}

	private static Pick pick(RandomGenerator random, List<Thing> from, boolean good) {
		int all = 0;
		for (Thing t : from) if (good || !t.good) all += weight(t, good);
		int n = random.nextInt(all);
		for (Thing t : from) if ((good || !t.good) && (n -= weight(t, good)) < 0) return new Pick(t.item, t.min + random.nextInt(t.max - t.min + 1));
		throw new IllegalStateException();
	}
	/** In good chests the good things are three times as likely. */
	private static int weight(Thing t, boolean good) { return good && t.good ? 3 * t.weight : t.weight; }
}
