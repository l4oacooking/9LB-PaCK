package dev.season.jobs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** All kinds of jobs. The pay is for one piece; the bank's own price counts if that would be better, see {@link Board#pay}. */
public final class Kinds {
	private static final Map<String, Kind> ALL = new LinkedHashMap<>();

	private Kinds() {}

	/** The kind with this id, or null if a later version has dropped it. */
	public static Kind get(String id) { return ALL.get(id); }
	public static List<Kind> all() { return List.copyOf(ALL.values()); }

	private static void add(Kind k) { if (ALL.put(k.id(), k) != null) throw new IllegalStateException("Two jobs called " + k.id()); }
	private static List<Integer> list(int... n) { List<Integer> l = new ArrayList<>(); for (int i : n) l.add(i); return List.copyOf(l); }
	private static void goods(String group, String icon, String what, String name, double each, String hint, int... n) { add(new Kind("bring_" + icon, group, true, what, icon, name, hint, each, 1, false, list(n))); }
	private static void goods(String group, String icon, String name, double each, String hint, int... n) { goods(group, icon, icon, name, each, hint, n); }
	private static void nether(String icon, String name, double each, String hint, int... n) { add(new Kind("bring_" + icon, "nether", true, icon, icon, name, hint, each, 1, true, list(n))); }
	private static void task(String id, String group, String icon, String what, String title, double each, String hint, int... n) { add(new Kind(id, group, false, what, icon, title, hint, each, 1, false, list(n))); }
	private static void way(String id, String icon, String what, String title, double each, String hint, int... n) { add(new Kind(id, "way", false, what, icon, title, hint, each, 100, false, list(n))); }

	static {
		// What workers bring, or what is made of it, has to pay less than the 1.8 times the bank's price for which they sell it. Otherwise one could buy it from them and hand it in here.
		goods("dig", "sand", "sand", 0, "The bank is building a beach. Do not ask.", 64, 128, 192);
		goods("dig", "gravel", "gravel", 0, "For the paths behind the bank.", 128, 192, 256);
		goods("dig", "clay_ball", "clay balls", 0, "Found in rivers, swamps and lush caves.", 64, 96, 128);
		goods("dig", "cobblestone", "cobblestone", 0, "You have some. Everybody has some.", 256, 384, 512);
		goods("dig", "obsidian", "obsidian", 28, "The old vault door needs a big brother.", 8, 16);
		goods("wood", "oak_log", "oak_log,spruce_log,birch_log", "logs", 0, "Oak, spruce or birch, also mixed.", 64, 128, 192);
		goods("wood", "torch", "torches", .55, "It is dark down in the vault.", 128, 192);
		goods("wood", "bookshelf", "bookshelves", 45, "Accounts from ten years have to go somewhere.", 4, 8);
		goods("wood", "apple", "apples", 0, "Oak leaves drop them, now and then.", 16, 32);
		goods("ore", "coal", "coal", 0, "The bank's stove is hungry.", 32, 64);
		goods("ore", "copper_ingot", "copper ingots", 6, "Coins do not make themselves.", 32, 64);
		goods("ore", "iron_ingot", "iron ingots", 14, "For new bars at the counter.", 16, 32, 48);
		goods("ore", "redstone", "redstone dust", 5, "The alarm has to run on something.", 32, 64);
		goods("ore", "lapis_lazuli", "lapis lazuli", 8, "The bank signs everything in blue.", 16, 32);
		goods("oven", "glass", "glass", .85, "Somebody threw a snowball through the window.", 64, 128);
		goods("oven", "bricks", "brick blocks", 3.4, "Smelt clay balls, four bricks make a block.", 16, 32);
		goods("oven", "stone_bricks", "stone bricks", .25, "Cracked ones are not wanted.", 192, 256);
		goods("oven", "lantern", "lanterns", 24, "For the way home after closing time.", 4, 8);
		goods("kitchen", "bread", "loaves of bread", 2.5, "Breakfast for the staff.", 16, 32);
		goods("kitchen", "cooked_cod", "cooked cod", 8, "Friday is fish day.", 10, 20, 30);
		goods("kitchen", "cooked_beef", "steaks", 9, "Well done, please.", 16, 32);
		goods("kitchen", "pumpkin_pie", "pumpkin pies", 6, "Pumpkin, sugar and an egg.", 8, 16);
		goods("kitchen", "cake", "cakes", 40, "It is somebody's birthday. Do not crush them.", 2, 3);
		goods("kitchen", "golden_carrot", "golden carrots", 24, "The bank likes its vegetables expensive.", 8, 16);
		goods("farm", "carrot", "carrots", 0, "Raw and crunchy.", 64, 128, 192);
		goods("farm", "potato", "potatoes", 0, "Poisonous ones do not count.", 64, 128, 192);
		goods("farm", "pumpkin", "pumpkins", 0, "Without a face, please.", 32, 64);
		goods("farm", "sugar_cane", "sugar cane", 0, "For paper. The bank eats paper.", 128, 192);
		goods("farm", "sweet_berries", "sweet berries", 0, "Mind the thorns.", 64, 128);
		goods("farm", "kelp", "kelp", 0, "Fresh from the sea, not dried.", 256, 384);
		goods("farm", "honey_bottle", "honey bottles", 36, "Light a campfire below the hive first.", 4, 8);
		goods("farm", "poppy", "poppy,dandelion,cornflower,azure_bluet,oxeye_daisy,allium,blue_orchid,red_tulip,orange_tulip,white_tulip,pink_tulip,lily_of_the_valley", "small flowers", 1, "Any kind, any colour. It is for a wedding.", 32, 64);
		goods("animals", "white_wool", "#minecraft:wool", "wool", 0, "Any colour, also mixed.", 16, 32, 48);
		goods("animals", "leather", "leather", 14, "For the chairs in the big office.", 10, 16, 24);
		goods("animals", "egg", "egg,brown_egg,blue_egg", "eggs", 7, "From chickens of any colour.", 16, 32);
		goods("monsters", "string", "string", 7, "Spiders have plenty.", 16, 32);
		goods("monsters", "bone", "bones", 7, "The bank's dog says thank you.", 16, 32);
		goods("monsters", "gunpowder", "gunpowder", 18, "For the fireworks. Really.", 8, 16);
		goods("monsters", "slime_ball", "slime balls", 20, "Try a swamp when the moon is full.", 8, 16);
		nether("quartz", "Nether quartz", 8, "It sparkles so nicely on the counter.", 32, 64);
		nether("glowstone", "glowstone blocks", 30, "The lamps in the hall are weak.", 8, 16);
		nether("blaze_rod", "blaze rods", 46, "Keep away from curtains.", 4, 8);

		task("breed_cow", "animals", "wheat", "bred/cow,mooshroom", "Breed %s cows", 25, "Feed two of them wheat. Every calf counts.", 5, 10);
		task("breed_sheep", "animals", "white_wool", "bred/sheep", "Breed %s sheep", 24, "Feed two of them wheat. Every lamb counts.", 5, 10);
		task("breed_pig", "animals", "carrot", "bred/pig", "Breed %s pigs", 25, "They take carrots, potatoes and beetroots.", 5, 10);
		task("breed_chicken", "animals", "wheat_seeds", "bred/chicken", "Breed %s chickens", 18, "Only with seeds. Thrown eggs do not count.", 6, 12);
		way("boat", "oak_boat", "custom/boat_one_cm", "Go %s blocks by boat", .04, "Rowing on ice counts, too, and is a lot faster.", 1000, 2000);
		way("cart", "minecart", "custom/minecart_one_cm", "Go %s blocks by minecart", .08, "Going back and forth is allowed.", 500, 1000);
		way("horse", "saddle", "custom/horse_one_cm", "Ride a horse %s blocks", .16, "Donkeys and mules are horses, too, says the bank.", 1000, 2000);
		way("swim", "cod", "custom/swim_one_cm", "Swim %s blocks", .7, "Properly, with your head in the water.", 200, 400);
		way("run", "leather_boots", "custom/sprint_one_cm", "Run %s blocks", .07, "Walking does not count. Take something to eat.", 2000, 4000);
		way("climb", "ladder", "custom/climb_one_cm", "Climb %s blocks", 1.6, "Ladders, vines and scaffolding.", 80, 160);
		task("jump", "way", "rabbit_foot", "custom/jump", "Jump %s times", .5, "The neighbours will wonder.", 200, 400);
		task("kill_zombie", "monsters", "rotten_flesh", "killed/zombie,husk,drowned,zombie_villager", "Defeat %s zombies", 12, "Husks and drowned count as well.", 10, 20);
		task("kill_skeleton", "monsters", "bow", "killed/skeleton,stray,bogged,parched", "Defeat %s skeletons", 15, "Strays and bogged count as well.", 8, 15);
		task("kill_spider", "monsters", "cobweb", "killed/spider,cave_spider", "Defeat %s spiders", 15, "Better at night, by day they leave you alone.", 6, 12);
		task("kill_creeper", "monsters", "gunpowder", "killed/creeper", "Defeat %s creepers", 28, "One that blows up is not defeated.", 4, 8);
		task("kill_enderman", "monsters", "ender_pearl", "killed/enderman", "Defeat %s endermen", 48, "Look them in the eyes, if you dare.", 3, 5);
		task("kill_raider", "monsters", "crossbow", "killed/pillager,vindicator,evoker,ravager", "Defeat %s pillagers", 38, "All of their friends count, too.", 4, 8);
		add(new Kind("kill_blaze", "nether", false, "killed/blaze", "blaze_powder", "Defeat %s blazes", "In a Nether fortress. Snowballs help.", 36, 1, true, list(5, 10)));
		add(new Kind("kill_magma", "nether", false, "killed/magma_cube", "magma_cream", "Defeat %s magma cubes", "The small ones count, too.", 16, 1, true, list(10, 20)));
		add(new Kind("nether_time", "nether", false, "place/nether", "netherrack", "Stay %s min in the Nether", "Come back alive.", .6, 1, true, list(300, 480)));
		task("fish", "farm", "fishing_rod", "custom/fish_caught", "Catch %s fish", 21, "Whatever hangs on the hook counts.", 8, 15);
		task("harvest", "farm", "wheat", "ripe/wheat,carrots,potatoes,beetroots", "Harvest %s ripe crops", 2.4, "Wheat, carrots, potatoes or beetroots. Small ones do not count.", 64, 128);
		task("plant", "wood", "oak_sapling", "used/#minecraft:saplings", "Plant %s saplings", 4, "Any kind. The forest has looked better.", 16, 32);
		task("chop", "wood", "iron_axe", "mined/#minecraft:logs", "Chop down %s logs", 1, "You keep the wood.", 64, 128);
		task("mine_stone", "ore", "stone_pickaxe", "mined/stone,deepslate,granite,diorite,andesite,tuff", "Mine %s blocks of stone", .9, "Deepslate, granite, diorite, andesite and tuff count, too.", 200, 400);
		task("mine_iron", "ore", "raw_iron", "ore/iron_ore,deepslate_iron_ore", "Mine %s iron ore", 13, "Not with silk touch. You keep what drops.", 12, 24);
		task("mine_diamond", "ore", "diamond", "ore/diamond_ore,deepslate_diamond_ore", "Mine %s diamond ore", 110, "Not with silk touch. You keep the diamonds, of course.", 2, 3);
		task("deep", "ore", "deepslate", "place/deep", "Stay %s min below height -30", .6, "It counts all your time down there. Bring torches.", 300, 480);
		task("enchant", "home", "enchanting_table", "custom/enchant_item", "Enchant %s things", 25, "At an enchanting table. Books are fine.", 2, 3);
		task("trade", "home", "emerald", "custom/traded_with_villager", "Trade %s times with villagers", 5, "Selling and buying both count.", 8, 16);
		task("target", "home", "target", "custom/target_hit", "Hit a target block %s times", 3, "Arrows, snowballs, tridents: anything that flies.", 10, 20);
		task("notes", "home", "note_block", "custom/play_noteblock,tune_noteblock", "Play a note block %s times", .5, "By hand. It does not have to sound good.", 25, 50);
		task("cake", "home", "cake", "custom/eat_cake_slice", "Eat %s slices of cake", 17, "One cake has seven. Somebody has to do it.", 7, 14);
	}
}
