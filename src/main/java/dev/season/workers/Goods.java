package dev.season.workers;

import java.util.ArrayList;
import java.util.List;

/**
 * One of the normal things a worker brings. Treasure is not on the list and never will be.
 * @param id Minecraft's name of the item @param worth the price of a piece if the bank does not buy it @param seconds one piece takes at normal pace
 */
public record Goods(String id, Group group, double worth, double seconds) {
	public enum Group {
		WOOD("Wood", Trade.LUMBERJACK), STONE("Stone", Trade.MASON), EARTH("Earth", Trade.NAVVY), FARM("Farm", Trade.SHEPHERD), PLANTS("Plants", Trade.GARDENER);

		public final String title;
		public final Trade lovedBy;
		Group(String title, Trade lovedBy) { this.title = title; this.lovedBy = lovedBy; }
	}

	/** One load is ten stacks: more nobody can carry. */
	public static final int MOST_STACKS = 10;
	/** Messages name goods by their place in this list, so new ones go to the end of their group and both sides need the same version. */
	public static final List<Goods> ALL = all();

	private static List<Goods> all() {
		List<Goods> all = new ArrayList<>();
		add(all, Group.WOOD, 0.9, 1.6, "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log", "pale_oak_log");
		add(all, Group.WOOD, 0.1, 0.5, "stick", "bamboo");
		add(all, Group.WOOD, 0.3, 0.8, "oak_leaves", "spruce_leaves", "birch_leaves");
		add(all, Group.STONE, 0.2, 0.7, "cobblestone", "stone", "andesite", "diorite", "granite", "tuff", "cobbled_deepslate", "sandstone", "red_sandstone");
		add(all, Group.STONE, 0.5, 1.2, "calcite", "dripstone_block", "smooth_basalt", "terracotta");
		add(all, Group.STONE, 1.2, 2.5, "coal");
		add(all, Group.EARTH, 0.15, 0.5, "dirt", "grass_block", "coarse_dirt", "podzol");
		// Mud dries to clay, which the bank buys, so it may not be cheap.
		add(all, Group.EARTH, 1.2, 0.6, "mud");
		add(all, Group.EARTH, 0.5, 0.6, "sand", "red_sand", "gravel");
		add(all, Group.EARTH, 0.5, 0.9, "clay_ball", "flint", "moss_block");
		add(all, Group.EARTH, 0.3, 0.4, "snow_block");
		add(all, Group.FARM, 0.5, 0.8, "wheat", "carrot", "potato", "beetroot", "pumpkin", "melon_slice", "sugar_cane", "sweet_berries", "cocoa_beans");
		add(all, Group.FARM, 0.1, 0.4, "wheat_seeds");
		add(all, Group.FARM, 0.9, 1.6, "white_wool", "feather", "apple");
		add(all, Group.FARM, 0.3, 0.7, "kelp", "cactus");
		add(all, Group.PLANTS, 0.6, 1.2, "dandelion", "poppy", "cornflower", "oxeye_daisy", "azure_bluet", "allium", "lily_of_the_valley", "blue_orchid", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip");
		add(all, Group.PLANTS, 0.9, 1.6, "sunflower", "rose_bush", "peony", "lilac", "pink_petals", "wildflowers");
		add(all, Group.PLANTS, 0.3, 0.8, "fern", "short_grass", "vine", "lily_pad", "brown_mushroom", "red_mushroom", "seagrass");
		return List.copyOf(all);
	}

	private static void add(List<Goods> to, Group group, double worth, double seconds, String... ids) { for (String id : ids) to.add(new Goods(id, group, worth, seconds)); }
}
