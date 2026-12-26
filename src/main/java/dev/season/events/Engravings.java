package dev.season.events;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Which engraving fits a story that somebody else has written, by the words in it. */
final class Engravings {
	/** For the first time somebody does something, by the advancement. */
	private static final Map<String, String> FIRSTS = Map.ofEntries(Map.entry("end/kill_dragon", "dragon"), Map.entry("end/elytra", "dragon"), Map.entry("nether/summon_wither", "wither"), Map.entry("nether/get_wither_skull", "wither"), Map.entry("story/mine_diamond", "diamond"),
		Map.entry("story/shiny_gear", "diamond"), Map.entry("nether/obtain_ancient_debris", "cave"), Map.entry("husbandry/fishy_business", "fish"), Map.entry("adventure/hero_of_the_village", "village"), Map.entry("adventure/very_very_frightening", "storm"),
		Map.entry("adventure/fall_from_world_height", "fall"), Map.entry("adventure/kill_all_mobs", "night"), Map.entry("adventure/adventuring_time", "village"), Map.entry("story/enchant_item", "swords"), Map.entry("story/cure_zombie_villager", "night"));
	private static final Map<String, String> WORDS = new LinkedHashMap<>();
	static {
		add("dragon", "dragon", "elytra");
		add("wither", "wither");
		add("trophy", "tournament", "winner", "wins", "won ", "champion", "trophy", "award", "race", "parkour", "contest", "karaoke", "last one", "hunger", "manhunt", "spleef", "museum", "record");
		add("swords", "bounty", "wanted", "killed", "hunter", "duel", "head of");
		add("fish", "fish", "boat");
		add("money", "bank", "loan", "$", "price", "licence", "shop", "stall", "job");
		add("bed", "bed ", "slept", "sleep");
		add("cart", "treasure", "map", "buried", "worker");
		add("diamond", "diamond", "emerald");
		add("creeper", "creeper");
		add("moon", "moon", "night");
		add("village", "concert", "tour", "stage", "home", "village", "town");
	}

	private Engravings() {}

	private static void add(String art, String... words) { for (String w : words) WORDS.putIfAbsent(w, art); }

	static String first(String id) {
		return FIRSTS.getOrDefault(id, id.startsWith("nether/") || id.equals("story/enter_the_nether") ? "nether" : id.startsWith("end/") || id.equals("story/enter_the_end") ? "void" : "trophy");
	}

	static String guess(String headline, String text) {
		for (String s : new String[] {headline, text}) {
			String all = (s + " ").toLowerCase(Locale.ROOT);
			for (Map.Entry<String, String> e : WORDS.entrySet()) if (all.contains(e.getKey())) return e.getValue();
		}
		return "press";
	}
}
