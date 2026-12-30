package dev.season.games;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Everything an item race can ask for. Five levels: from "look down" to "you need a cave, a furnace and luck". */
public final class RaceThings {
	/** What the land around has to offer. */
	public enum Need { TREES, SAND, SNOW, ANIMALS, WATER, /** It is not set to peaceful. This and everything after it is only for bingo, see {@link Land}. */ MONSTERS,
		COWS, SHEEP, CHICKENS, FISH, CANE, PUMPKINS, MUSHROOMS, KELP, CLAY, APPLES, WHEAT, EMERALDS }

	/**
	 * @param accepts item ids, or a tag with # in front: any of them counts. The first one that is an item is the picture.
	 * @param family two things of one family are never on the same list
	 * @param hint for those who have never made one
	 */
	public record Thing(String title, int level, String family, String hint, Set<Need> needs, List<String> accepts) {
		public String picture() { return accepts.stream().filter(a -> !a.startsWith("#")).findFirst().orElseThrow(); }
	}

	public static final int LEVELS = 5;
	public static final List<Thing> ALL = List.of(
		// Look around.
		t("Cobblestone", 1, "stone", "Dig up some stone.", "cobblestone"),
		t("A stick", 1, "stick", "Two planks above each other make four.", "stick"),
		t("A wooden slab", 1, "slab", "Three planks in a row.", "oak_slab", "#minecraft:wooden_slabs"),
		t("A bowl", 1, "bowl", "Three planks in the shape of a bowl.", "bowl"),
		t("A wooden button", 1, "button", "One plank is enough.", "oak_button", "#minecraft:wooden_buttons"),
		t("A speckled stone", 1, "speckled", "Granite, diorite or andesite, a little below the grass.", "granite", "diorite", "andesite"),
		t("Any sapling", 1, "sapling", "Leaves drop them. Take off a lot of leaves.", Need.TREES, "oak_sapling", "#minecraft:saplings"),
		t("Sand", 1, "sand", "On beaches and in deserts.", Need.SAND, "sand", "red_sand"),
		t("A snowball", 1, "snow", "Dig snow with a shovel.", Need.SNOW, "snowball"),

		// A few minutes at the workbench.
		t("A furnace", 2, "furnace", "Eight cobblestone in a ring.", "furnace"),
		t("Any door", 2, "door", "Six planks, two wide and three high.", "oak_door", "#minecraft:wooden_doors"),
		t("A ladder", 2, "ladder", "Seven sticks in the shape of an H.", "ladder"),
		t("A chest", 2, "chest", "Eight planks in a ring.", "chest"),
		t("A lever", 2, "lever", "A stick on a cobblestone.", "lever"),
		t("Any wooden trapdoor", 2, "trapdoor", "Six planks, three wide and two high.", "oak_trapdoor", "#minecraft:wooden_trapdoors"),
		t("Any sign", 2, "sign", "Six planks and a stick.", "oak_sign", "#minecraft:signs"),
		t("A barrel", 2, "barrel", "Six planks at the sides, a slab above and below.", "barrel"),
		t("Any fence gate", 2, "gate", "Four sticks and two planks in between.", "oak_fence_gate", "#minecraft:fence_gates"),
		t("Any boat", 2, "boat", "Five planks in the shape of a boat.", "oak_boat", "#minecraft:boats"),
		t("Any stone wall", 2, "wall", "Six cobblestone, three wide and two high.", "cobblestone_wall", "#minecraft:walls"),
		t("Any wool", 2, "wool", "Hit a sheep. Sorry, sheep.", Need.ANIMALS, "white_wool", "#minecraft:wool"),
		t("A clay ball", 2, "clay", "The grey patches at the bottom of shallow water.", Need.WATER, "clay_ball"),

		// Something has to burn first.
		t("Coal or charcoal", 3, "coal", "Black dots in the stone, or a log in a furnace.", "coal", "charcoal"),
		t("A torch", 3, "coal", "Coal or charcoal on a stick.", "torch"),
		t("Smooth stone", 3, "stone", "Put cobblestone through the furnace twice.", "smooth_stone"),
		t("Stone bricks", 3, "stone", "Cobblestone through the furnace, then four together.", "stone_bricks"),
		t("Raw iron", 3, "iron", "Beige dots in the stone. Your pickaxe is good enough.", "raw_iron"),
		t("Raw copper", 3, "copper", "Orange and green dots in the stone.", "raw_copper"),
		t("A smoker", 3, "furnace", "A furnace with four logs around it.", "smoker"),
		t("A campfire", 3, "campfire", "Three sticks, a coal in the middle, three logs below.", "campfire"),
		t("Glass", 3, "glass", "Sand in a furnace.", Need.SAND, "glass"),
		t("Any cooked meat", 3, "meat", "Something with legs, and a furnace.", Need.ANIMALS, "cooked_beef", "cooked_porkchop", "cooked_mutton", "cooked_chicken", "cooked_rabbit"),
		t("Any bed", 3, "wool", "Three wool of one colour above three planks.", Need.ANIMALS, "red_bed", "#minecraft:beds"),
		t("A painting or item frame", 3, "leather", "Eight sticks around a wool or a leather.", Need.ANIMALS, "painting", "item_frame"),

		// Iron and copper.
		t("A bucket", 4, "iron", "Three iron ingots in the shape of a V.", "bucket", "water_bucket"),
		t("Shears", 4, "iron", "Two iron ingots, one above the other's corner.", "shears"),
		t("A shield", 4, "shield", "Six planks and an iron ingot.", "shield"),
		t("An iron pickaxe", 4, "iron", "Three iron ingots and two sticks.", "iron_pickaxe"),
		t("A lantern", 4, "lantern", "Eight iron nuggets around a torch.", "lantern"),
		t("A stonecutter", 4, "cutter", "An iron ingot on three stone.", "stonecutter"),
		t("A lightning rod", 4, "copper", "Three copper ingots, one above the other.", "lightning_rod"),
		t("A tripwire hook", 4, "hook", "Iron ingot, stick, plank, from top to bottom.", "tripwire_hook"),
		t("Flint and steel", 4, "flint", "Dig gravel until flint falls out, then add an iron ingot.", "flint_and_steel"),
		t("An iron helmet", 4, "armour", "Five iron ingots.", "iron_helmet"),

		// Deep down.
		t("A minecart", 5, "cart", "Five iron ingots in the shape of a cart.", "minecart"),
		t("A hopper", 5, "hopper", "Five iron ingots and a chest.", "hopper"),
		t("A block of iron", 5, "block", "Nine iron ingots.", "iron_block"),
		t("A blast furnace", 5, "furnace", "Five iron ingots, a furnace and three smooth stone.", "blast_furnace"),
		t("A bucket of lava", 5, "lava", "Lakes of it lie in deep caves. Do not fall in.", "lava_bucket"),
		t("Redstone dust", 5, "redstone", "Deep down, red and glowing when you touch it. It needs an iron pickaxe.", "redstone"),
		t("Raw gold", 5, "gold", "Deep down. It needs an iron pickaxe.", "raw_gold"),
		t("Lapis lazuli", 5, "lapis", "Blue dots, most of them about 60 blocks below the sea.", "lapis_lazuli"),
		t("An iron door", 5, "door", "Six iron ingots, two wide and three high.", "iron_door"),
		t("Iron bars", 5, "bars", "Six iron ingots, three wide and two high.", "iron_bars"));

	private RaceThings() {}

	private static Thing t(String title, int level, String family, String hint, String... accepts) { return t(title, level, family, hint, null, accepts); }
	private static Thing t(String title, int level, String family, String hint, Need need, String... accepts) {
		return new Thing(title, level, family, hint, need == null ? Set.of() : Set.of(need), List.of(accepts).stream().map(a -> a.startsWith("#") ? a : "minecraft:" + a).toList());
	}

	/** One of every level, the easy ones first. Only what this land has, never two of a family, and nothing that was {@code lastTime} on the list. */
	public static List<Thing> pick(EnumSet<Need> land, Set<String> lastTime, Random random) {
		List<Thing> list = new ArrayList<>();
		Set<String> families = new HashSet<>();
		for (int level = 1; level <= LEVELS; level++) {
			int want = level;
			List<Thing> can = ALL.stream().filter(t -> t.level == want && land.containsAll(t.needs) && !families.contains(t.family)).toList(), fresh = can.stream().filter(t -> !lastTime.contains(t.title)).toList();
			List<Thing> from = fresh.isEmpty() ? can : fresh;
			Thing t = from.get(random.nextInt(from.size()));
			list.add(t);
			families.add(t.family);
		}
		return list;
	}
}
