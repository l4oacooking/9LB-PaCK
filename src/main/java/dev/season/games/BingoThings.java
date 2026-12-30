package dev.season.games;

import static dev.season.games.BingoThings.Step.*;

import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Stream;

/**
 * What a bingo card can ask for, and about how long it takes. Nothing anybody has by the way in the first minutes: each of these needs a plan, a trip or a fight.
 * There is no way into the Nether or the End from a tournament, it is always day there, and nobody can count on a village or a chest. So nothing here needs any of that.
 */
public final class BingoThings {
	/** One part of the way to a thing. Whoever needs it for five things does it once. The minutes are those of somebody who knows the game and hurries. */
	public enum Step {
		CAVE(2), IRON(4, CAVE), COPPER(3, CAVE),
		/** Down to where the diamonds are, with an iron pickaxe. */
		DEEP(4, IRON), REDSTONE(1, DEEP), LAVA(1, DEEP), LAPIS(2, DEEP), GOLD(3, DEEP),
		/** The first two. */
		DIAMONDS(5, DEEP),
		/** The third one, for the pickaxe that breaks obsidian. */
		PICKAXE(2, DIAMONDS),
		EMERALDS(7, Need.EMERALDS, IRON), SPIDERS(3, Need.MONSTERS, CAVE), CREEPERS(4, Need.MONSTERS, CAVE),
		COWS(3, Need.COWS), SHEEP(2, Need.SHEEP), CHICKENS(3, Need.CHICKENS), FISH(3, Need.FISH), CANE(3, Need.CANE), PUMPKINS(4, Need.PUMPKINS), MUSHROOMS(4, Need.MUSHROOMS), KELP(3, Need.KELP), CLAY(2, Need.CLAY),
		SAND(1, Need.SAND), APPLES(3, Need.APPLES), WHEAT(6, Need.WHEAT);

		public final int minutes;
		private final Need need;
		private final Step before;
		Step(int minutes) { this(minutes, null, null); }
		Step(int minutes, Step before) { this(minutes, null, before); }
		Step(int minutes, Need need) { this(minutes, need, null); }
		Step(int minutes, Need need, Step before) { this.minutes = minutes; this.need = need; this.before = before; }
	}

	/** @param bits the steps, also those that come before others, one bit for each @param own minutes for what only this one needs */
	public record Task(Thing thing, int bits, int own) {
		/** Minutes for whoever does nothing else. */
		public int alone() { return own + minutes(bits); }
	}

	private static final Step[] STEPS = Step.values();
	/** The most minutes of the levels 1 to 4; whatever takes longer is 5. */
	private static final int[] LEVELS = { 9, 12, 15, 18 };

	public static final List<Task> ALL = List.of(
		// A cave and some iron, or one trip over the land.
		t("A smithing table", "smithing", 1, "Two iron ingots above four planks.", s(IRON), "smithing_table"),
		t("An iron chain", "chain", 1, "Nugget, ingot, nugget, from top to bottom.", s(IRON), "iron_chain"),
		t("A cauldron", "cauldron", 2, "Seven iron ingots in the shape of a U.", s(IRON), "cauldron"),
		t("Rails", "cart", 2, "Six iron ingots at the sides, a stick in the middle.", s(IRON), "rail"),
		t("A hopper", "hopper", 2, "Five iron ingots in the shape of a V around a chest.", s(IRON), "hopper"),
		t("An iron chestplate", "armour", 2, "Eight iron ingots.", s(IRON), "iron_chestplate"),
		t("A blast furnace", "blast", 3, "Five iron ingots around a furnace, on three smooth stone.", s(IRON), "blast_furnace"),
		t("A block of iron", "iron", 3, "Nine iron ingots.", s(IRON), "iron_block"),
		t("A lodestone", "lodestone", 3, "An iron ingot with eight chiseled stone bricks around it.", s(IRON), "lodestone"),
		t("A lightning rod", "rod", 1, "Three copper ingots on top of each other.", s(COPPER), "lightning_rod"),
		t("A lead", "lead", 2, "Five string from spiders. They live in dark caves.", s(SPIDERS), "lead"),
		t("Leather horse armour", "leather", 5, "Seven leather in the shape of an H.", s(COWS), "leather_horse_armor"),
		t("A suspicious stew", "stew", 2, "A bowl, a red and a brown mushroom and a small flower.", s(MUSHROOMS), "suspicious_stew"),
		t("A block of dried kelp", "kelp", 4, "Kelp from the sea in a furnace, nine of them make a block.", s(KELP), "dried_kelp_block"),
		t("Any glazed terracotta", "clay", 5, "Smelt eight clay blocks, put a dye in their middle, smelt one again.", s(CLAY), colours("glazed_terracotta")),
		t("Any harness", "harness", 2, "Three leather above wool, with glass on both sides of it.", s(COWS, SHEEP, SAND), colours("harness")),

		// The deep caves, or two trips.
		t("A piston", "piston", 1, "Three planks, four cobblestone, an iron ingot and redstone dust.", s(REDSTONE), "piston"),
		t("A compass", "compass", 1, "Four iron ingots around redstone dust.", s(REDSTONE), "compass"),
		t("A note block", "note", 1, "Eight planks around redstone dust.", s(REDSTONE), "note_block"),
		t("A block of redstone", "redstone", 1, "Nine redstone dust.", s(REDSTONE), "redstone_block"),
		t("A bucket of lava", "lava", 1, "Lava lies in the deep caves.", s(LAVA), "lava_bucket"),
		t("A minecart with a hopper", "hopper", 4, "Five iron ingots for each of them, and a chest.", s(IRON), "hopper_minecart"),
		t("A crossbow", "bow", 1, "Three sticks, two string, an iron ingot and a tripwire hook.", s(IRON, SPIDERS), "crossbow"),
		t("A saddle", "saddle", 1, "Three leather and an iron ingot.", s(IRON, COWS), "saddle"),
		t("An animal in a bucket", "fish", 1, "Right-click a fish with a bucket of water.", s(IRON, FISH), "salmon_bucket", "cod_bucket", "tropical_fish_bucket", "pufferfish_bucket", "axolotl_bucket", "tadpole_bucket"),
		t("A jack o'lantern", "pumpkin", 1, "Cut a face into a pumpkin with shears, then put it above a torch.", s(IRON, PUMPKINS), "jack_o_lantern"),
		t("A pumpkin pie", "pumpkin", 1, "A pumpkin, sugar from sugar cane and an egg.", s(PUMPKINS, CANE, CHICKENS), "pumpkin_pie"),
		t("A bookshelf", "book", 4, "Three books between six planks. A book is three paper and leather.", s(CANE, COWS), "bookshelf"),
		t("A lectern", "book", 5, "Four wooden slabs around a bookshelf.", s(CANE, COWS), "lectern"),
		t("A firework rocket", "firework", 1, "Paper and gunpowder from a creeper.", s(CREEPERS, CANE), "firework_rocket"),

		// Gold and lapis, a lot of iron, or a real fight.
		t("A crafter", "crafter", 2, "Five iron ingots, a crafting table, two redstone dust and a dropper.", s(REDSTONE), "crafter"),
		t("A block of lapis", "lapis", 1, "Nine lapis lazuli.", s(LAPIS), "lapis_block"),
		t("An anvil", "anvil", 8, "Three blocks of iron above four ingots: 31 in all.", s(IRON), "anvil"),
		t("A golden pressure plate", "plate", 1, "Two gold ingots beside each other.", s(GOLD), "light_weighted_pressure_plate"),
		t("A golden helmet", "gold armour", 2, "Five gold ingots.", s(GOLD), "golden_helmet"),
		t("A clock", "clock", 1, "Four gold ingots around redstone dust.", s(GOLD, REDSTONE), "clock"),
		t("A dispenser", "dispenser", 1, "Seven cobblestone, a bow and redstone dust.", s(REDSTONE, SPIDERS), "dispenser"),
		t("TNT", "tnt", 7, "Five gunpowder from creepers and four sand, crosswise.", s(CREEPERS, SAND), "tnt"),
		t("An emerald", "emerald", 1, "Look for the ore in the mountains.", s(EMERALDS), "emerald"),
		t("A fermented spider eye", "spider eye", 1, "A spider's eye, a brown mushroom and sugar.", s(SPIDERS, CANE, MUSHROOMS), "fermented_spider_eye"),
		t("A book and quill", "book", 1, "A book, a feather and ink from a squid.", s(CANE, COWS, CHICKENS, FISH), "writable_book"),

		// Diamonds, or a lot of gold.
		t("A map", "compass", 2, "Eight paper around a compass.", s(REDSTONE, CANE), "map"),
		t("Powered rails", "cart", 2, "Six gold ingots, a stick and redstone dust.", s(GOLD, REDSTONE), "powered_rail"),
		t("A golden chestplate", "gold armour", 3, "Eight gold ingots.", s(GOLD), "golden_chestplate"),
		t("A block of gold", "gold", 4, "Nine gold ingots.", s(GOLD), "gold_block"),
		t("A jukebox", "jukebox", 1, "A diamond with eight planks around it.", s(DIAMONDS), "jukebox"),
		t("A diamond sword", "diamond", 1, "Two diamonds above a stick.", s(DIAMONDS), "diamond_sword"),
		t("A diamond pickaxe", "diamond", 1, "Three diamonds and two sticks.", s(PICKAXE), "diamond_pickaxe"),

		// The big ones.
		t("Obsidian", "obsidian", 1, "Water over lava, then a diamond pickaxe.", s(PICKAXE, LAVA), "obsidian"),
		t("Diamond boots", "diamond armour", 4, "Four diamonds.", s(DIAMONDS), "diamond_boots"),
		t("A diamond helmet", "diamond armour", 6, "Five diamonds.", s(DIAMONDS), "diamond_helmet"),
		t("Diamond leggings", "diamond armour", 8, "Seven diamonds.", s(DIAMONDS), "diamond_leggings"),
		t("A diamond chestplate", "diamond armour", 9, "Eight diamonds.", s(DIAMONDS), "diamond_chestplate"),
		t("A block of diamond", "diamond block", 12, "Nine diamonds.", s(DIAMONDS), "diamond_block"),
		t("A golden apple", "apple", 3, "Eight gold ingots around an apple. Apples fall from the leaves of oaks.", s(GOLD, APPLES), "golden_apple"),
		t("A minecart with TNT", "tnt", 8, "Five gunpowder and four sand for the TNT, five iron ingots for the minecart.", s(IRON, CREEPERS, SAND), "tnt_minecart"),
		t("A block of emerald", "emerald", 6, "Nine emeralds. Look for the ore in the mountains.", s(EMERALDS), "emerald_block"),
		t("A cake", "cake", 2, "Three buckets of milk, two sugar, an egg, three wheat. Bones help wheat grow.", s(IRON, COWS, CANE, CHICKENS, WHEAT), "cake"),
		t("An enchanting table", "enchanting", 4, "Four obsidian, two diamonds and a book. Obsidian needs a diamond pickaxe.", s(PICKAXE, LAVA, CANE, COWS), "enchanting_table"),
		t("An enchanted book", "enchanting", 5, "Put a book and lapis lazuli into an enchanting table of your own.", s(PICKAXE, LAVA, CANE, COWS, LAPIS), "enchanted_book"));

	private BingoThings() {}

	/** How long all these steps take together. */
	static int minutes(int bits) {
		int all = 0;
		for (int left = bits; left != 0; left &= left - 1) all += STEPS[Integer.numberOfTrailingZeros(left)].minutes;
		return all;
	}

	private static Task t(String title, String family, int own, String hint, EnumSet<Step> steps, String... accepts) {
		int alone = own + steps.stream().mapToInt(s -> s.minutes).sum(), level = 1 + (int) Arrays.stream(LEVELS).filter(most -> alone > most).count();
		EnumSet<Need> needs = EnumSet.noneOf(Need.class);
		for (Step s : steps) if (s.need != null) needs.add(s.need);
		return new Task(new Thing(title, level, family, hint, needs, Stream.of(accepts).map(a -> "minecraft:" + a).toList()), steps.stream().mapToInt(s -> 1 << s.ordinal()).sum(), own);
	}
	/** These and all that come before them. */
	private static EnumSet<Step> s(Step... last) {
		EnumSet<Step> all = EnumSet.noneOf(Step.class);
		for (Step s : last) for (Step x = s; x != null; x = x.before) all.add(x);
		return all;
	}
	private static String[] colours(String what) { return Stream.of("white", "red", "yellow", "light_gray", "gray", "black", "brown", "orange", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink").map(c -> c + "_" + what).toArray(String[]::new); }
}
