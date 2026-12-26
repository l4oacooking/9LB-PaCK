package dev.season.events;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What somebody carried when it happened, in words. */
final class Pockets {
	/** @param kind like "diamond" @param name like "Diamond" */
	record Thing(String kind, String name, int count) {}
	/** @param phrase "40 diamonds" @param worth how much of a pity it is */
	record Best(String phrase, double worth) {}

	/** Worth of one, and how many of them are called. */
	private record Rare(double worth, String many) {}

	private static final Map<String, Rare> RARE = Map.ofEntries(Map.entry("diamond", new Rare(20, "diamonds")), Map.entry("diamond_block", new Rare(180, "diamond blocks")), Map.entry("deepslate_diamond_ore", new Rare(25, "diamond ores")),
		Map.entry("diamond_ore", new Rare(25, "diamond ores")), Map.entry("netherite_ingot", new Rare(400, "netherite ingots")), Map.entry("netherite_block", new Rare(3600, "netherite blocks")), Map.entry("netherite_scrap", new Rare(90, "netherite scraps")),
		Map.entry("ancient_debris", new Rare(90, "pieces of ancient debris")), Map.entry("emerald", new Rare(5, "emeralds")), Map.entry("emerald_block", new Rare(45, "emerald blocks")), Map.entry("gold_ingot", new Rare(4, "gold ingots")),
		Map.entry("gold_block", new Rare(36, "gold blocks")), Map.entry("raw_gold", new Rare(4, "pieces of raw gold")), Map.entry("iron_ingot", new Rare(2, "iron ingots")), Map.entry("iron_block", new Rare(18, "iron blocks")),
		Map.entry("elytra", new Rare(1500, "pairs of wings")), Map.entry("nether_star", new Rare(1500, "nether stars")), Map.entry("totem_of_undying", new Rare(200, "totems, unused")), Map.entry("enchanted_golden_apple", new Rare(900, "enchanted golden apples")),
		Map.entry("golden_apple", new Rare(40, "golden apples")), Map.entry("trident", new Rare(500, "tridents")), Map.entry("mace", new Rare(1200, "maces")), Map.entry("heavy_core", new Rare(1000, "heavy cores")), Map.entry("dragon_egg", new Rare(3000, "dragon eggs")),
		Map.entry("dragon_head", new Rare(900, "dragon heads")), Map.entry("wither_skeleton_skull", new Rare(500, "wither skulls")), Map.entry("heart_of_the_sea", new Rare(500, "hearts of the sea")), Map.entry("echo_shard", new Rare(80, "echo shards")),
		Map.entry("beacon", new Rare(2000, "beacons")), Map.entry("shulker_box", new Rare(300, "shulker boxes")), Map.entry("netherite_sword", new Rare(420, "netherite swords")), Map.entry("netherite_pickaxe", new Rare(440, "netherite pickaxes")),
		Map.entry("diamond_pickaxe", new Rare(60, "diamond pickaxes")), Map.entry("diamond_sword", new Rare(40, "diamond swords")), Map.entry("diamond_chestplate", new Rare(160, "diamond chestplates")), Map.entry("netherite_chestplate", new Rare(560, "netherite chestplates")),
		Map.entry("ender_pearl", new Rare(6, "ender pearls")), Map.entry("lapis_lazuli", new Rare(1, "pieces of lapis")), Map.entry("events_money_bag", new Rare(400, "bags of the bank's money")), Map.entry("cake", new Rare(30, "cakes")));
	/** Worth a line of their own, because they are funny. */
	private static final Map<String, String> SILLY = Map.of("rotten_flesh", "pieces of rotten flesh", "poisonous_potato", "poisonous potatoes", "wheat_seeds", "seeds", "dirt", "blocks of dirt", "cobblestone", "blocks of cobblestone", "stick", "sticks",
		"spider_eye", "spider eyes", "bone", "bones", "egg", "eggs", "pumpkin_pie", "pumpkin pies");
	/** From here on it is a headline of its own. */
	static final double RICH = 160;

	private Pockets() {}

	/** The thing that hurts most. Never null; the phrase is empty if the pockets were. */
	static Best best(Collection<Thing> things) {
		Map<String, Thing> sum = new HashMap<>();
		for (Thing t : things) if (t.count > 0) sum.merge(t.kind.endsWith("_shulker_box") ? "shulker_box" : t.kind, t, (a, b) -> new Thing(a.kind, a.name, a.count + b.count));
		Best best = new Best("", 0);
		for (Map.Entry<String, Thing> e : sum.entrySet()) {
			Rare r = RARE.get(e.getKey());
			Thing t = e.getValue();
			if (r != null && r.worth * t.count > best.worth) best = new Best(phrase(t.count, t.name, r.many), r.worth * t.count);
		}
		if (!best.phrase.isEmpty()) return best;
		return sum.entrySet().stream().filter(e -> SILLY.containsKey(e.getKey())).max(java.util.Comparator.comparingInt(e -> e.getValue().count))
			.map(e -> new Best(phrase(e.getValue().count, e.getValue().name, SILLY.get(e.getKey())), 0)).orElse(best);
	}

	private static String phrase(int count, String one, String many) { return count == 1 ? article(one) : String.format(Locale.ROOT, "%,d", count) + " " + many; }

	/** "a diamond", "an elytra". */
	static String article(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		return (List.of('a', 'e', 'i', 'o', 'u').contains(n.isEmpty() ? 'x' : n.charAt(0)) ? "an " : "a ") + n;
	}
}
