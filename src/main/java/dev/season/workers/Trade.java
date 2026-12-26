package dev.season.workers;

/** What somebody is by trade. Everybody does every job, but their favourite work costs less. Each trade has a look of its own, in this order. */
public enum Trade {
	MINER("Miner", "digging", "iron_pickaxe"), LUMBERJACK("Lumberjack", "wood", "iron_axe"), GARDENER("Gardener", "flowers and plants", "iron_hoe"),
	NAVVY("Digger", "sand and earth", "iron_shovel"), SHEPHERD("Shepherd", "wool and crops", "shears"), MASON("Mason", "stone", "stone_pickaxe");

	public final String title, loves, tool;
	Trade(String title, String loves, String tool) { this.title = title; this.loves = loves; this.tool = tool; }

	public String look() { return name().toLowerCase(java.util.Locale.ROOT); }
	public static Trade of(int i) { return values()[Math.floorMod(i, values().length)]; }
}
