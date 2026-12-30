package dev.season.market;

import dev.season.api.Furniture;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The 14 groups of goods with a licence, and which of them an item belongs to. Knows items only by their id, so it can be tested without the game.
 * Things in no group (ores, ingots, sand, most mob drops, music discs, everything of other mods but {@link Furniture}) may be sold by anybody.
 */
public enum Group {
	WOOD("Wood and planks", "oak_log", "Logs, planks and everything sawn from them: stairs, doors, fences, signs and boats.", "oak_log", "spruce_planks", "birch_stairs", "cherry_door", "oak_sign", "stick", "ladder"),
	STONE("Stone and bricks", "stone_bricks", "Every kind of building stone: cobblestone, deepslate, sandstone, bricks, prismarine and what is cut from them.", "stone", "cobblestone", "bricks", "deepslate_tiles", "polished_andesite", "sandstone", "prismarine"),
	GLASS("Glass and colours", "light_blue_stained_glass", "Glass, dyes, concrete and terracotta.", "glass", "red_stained_glass", "blue_dye", "yellow_concrete", "orange_terracotta", "glass_bottle"),
	FOOD("Food", "bread", "Everything one can eat, raw or cooked.", "bread", "cooked_beef", "golden_carrot", "cake", "apple", "cooked_cod", "mushroom_stew"),
	ANIMALS("Farm animals", "egg", "What animals give and what they need: eggs, wool, leather, honey, milk, saddles and leads.", "egg", "white_wool", "leather", "honeycomb", "milk_bucket", "saddle", "lead"),
	BOOKS("Enchanted books", "enchanted_book", "Books with an enchantment.", "enchanted_book"),
	POTIONS("Potions", "brewing_stand", "Potions of every kind, tipped arrows and bottles o' enchanting.", "potion", "splash_potion", "tipped_arrow", "experience_bottle", "fermented_spider_eye", "brewing_stand"),
	TOOLS("Tools and armour", "iron_pickaxe", "Tools, weapons, armour, arrows and armour trims, enchanted or not.", "diamond_pickaxe", "iron_sword", "bow", "arrow", "diamond_chestplate", "shield", "fishing_rod", "bucket"),
	REDSTONE("Redstone", "repeater", "Redstone and everything that moves, switches or explodes with it, and all about rails.", "redstone", "repeater", "piston", "hopper", "observer", "rail", "tnt"),
	ROCKETS("Rockets and elytra", "firework_rocket", "Wings, rockets and firework stars.", "elytra", "firework_rocket", "firework_star"),
	NETHER("Nether things", "netherrack", "What comes from the Nether: quartz, glowstone, blaze rods, netherite, nether bricks, crimson and warped wood.", "quartz", "glowstone", "blaze_rod", "nether_wart", "netherite_ingot", "crimson_planks", "nether_bricks"),
	END("End things", "end_stone", "What comes from the End: shulker boxes, purpur, chorus, ender pearls and all of the dragon.", "shulker_box", "purpur_block", "ender_pearl", "end_rod", "chorus_fruit", "ender_chest", "dragon_head"),
	PLANTS("Plants and decoration", "poppy", "Saplings, flowers, leaves and corals, and what looks nice: paintings, frames, pots, banners and heads.", "oak_sapling", "poppy", "azalea", "vine", "painting", "item_frame", "flower_pot", "red_banner"),
	LIGHTS("Lights and furniture", "lantern", "Torches, lamps, candles, beds, carpets, chests, workbenches, curtains and all furniture.", "lantern", "torch", "red_bed", "candle", "bookshelf", "chest", "red_carpet", "anvil");

	private static final Set<String> WOODS = Set.of("oak", "spruce", "birch", "jungle", "acacia", "mangrove", "cherry", "bamboo"),
		SAWN = Set.of("log", "wood", "planks", "stairs", "slab", "fence", "gate", "door", "trapdoor", "button", "plate", "sign", "boat", "raft", "mosaic", "block"),
		STONES = Set.of("stone", "cobblestone", "granite", "diorite", "andesite", "deepslate", "tuff", "calcite", "sandstone", "prismarine", "bricks", "brick", "dripstone", "resin"),
		GEAR = Set.of("sword", "axe", "pickaxe", "shovel", "hoe", "spear", "helmet", "chestplate", "leggings", "boots", "template"),
		MEALS = Set.of("apple", "golden_apple", "enchanted_golden_apple", "golden_carrot", "bread", "cake", "cookie", "pumpkin_pie", "baked_potato", "potato", "carrot", "beetroot", "melon_slice", "dried_kelp", "sweet_berries", "glow_berries",
			"beef", "porkchop", "mutton", "chicken", "rabbit", "cod", "salmon", "tropical_fish", "pufferfish", "poisonous_potato"),
		FARM = Set.of("egg", "blue_egg", "brown_egg", "turtle_egg", "sniffer_egg", "frogspawn", "leather", "rabbit_hide", "rabbit_foot", "feather", "honeycomb", "honeycomb_block", "honey_bottle", "honey_block", "beehive", "bee_nest", "milk_bucket",
			"cod_bucket", "salmon_bucket", "tropical_fish_bucket", "pufferfish_bucket", "axolotl_bucket", "tadpole_bucket", "lead", "saddle", "name_tag", "wolf_armor", "turtle_scute", "armadillo_scute", "carrot_on_a_stick"),
		BREWED = Set.of("potion", "splash_potion", "lingering_potion", "tipped_arrow", "ominous_bottle", "experience_bottle", "fermented_spider_eye", "glistering_melon_slice", "brewing_stand"),
		KIT = Set.of("bow", "crossbow", "arrow", "spectral_arrow", "shield", "trident", "mace", "shears", "flint_and_steel", "fishing_rod", "brush", "spyglass", "compass", "recovery_compass", "clock", "bucket", "water_bucket", "lava_bucket", "powder_snow_bucket"),
		WIRED = Set.of("redstone", "redstone_block", "redstone_torch", "redstone_lamp", "repeater", "comparator", "piston", "sticky_piston", "slime_block", "observer", "hopper", "dispenser", "dropper", "crafter", "lever", "tripwire_hook", "target", "daylight_detector", "note_block",
			"tnt", "trapped_chest", "iron_door", "iron_trapdoor", "sculk_sensor", "calibrated_sculk_sensor", "stone_button", "stone_pressure_plate", "light_weighted_pressure_plate", "heavy_weighted_pressure_plate"),
		HELLISH = Set.of("nether", "netherrack", "netherite", "crimson", "warped", "soul", "basalt", "blackstone", "quartz", "magma", "blaze", "ghast", "wither", "piglin", "glowstone", "shroomlight", "weeping", "twisting"),
		HELL = Set.of("respawn_anchor", "ancient_debris", "lodestone", "fire_charge", "crying_obsidian"),
		FAR = Set.of("end", "ender", "purpur", "chorus", "shulker", "dragon"),
		GREEN = Set.of("sapling", "propagule", "leaves", "tulip", "coral", "mushroom", "moss", "azalea", "dripleaf", "vine", "roots", "seeds", "eyeblossom", "grass", "fern", "petals", "bush"),
		GROWN = Set.of("dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "torchflower", "sunflower", "lilac", "peony", "pitcher_plant", "pitcher_pod", "spore_blossom", "wildflowers", "leaf_litter",
			"cactus", "cactus_flower", "bamboo", "lily_pad", "seagrass", "kelp", "sea_pickle", "glow_lichen", "pale_hanging_moss", "bubble_coral", "carved_pumpkin", "cobweb"),
		DECOR = Set.of("painting", "item_frame", "glow_item_frame", "flower_pot", "decorated_pot", "armor_stand", "skeleton_skull", "zombie_head", "creeper_head", "player_head"),
		LIT = Set.of("torch", "lantern", "candle", "campfire", "froglight", "bulb", "bed", "carpet", "shelf", "chain", "bars"),
		HOUSE = Set.of("chest", "copper_chest", "barrel", "bookshelf", "chiseled_bookshelf", "lectern", "crafting_table", "furnace", "blast_furnace", "smoker", "smithing_table", "fletching_table", "cartography_table", "loom", "stonecutter", "grindstone", "composter", "cauldron",
			"anvil", "chipped_anvil", "damaged_anvil", "enchanting_table", "jukebox", "bell", "beacon", "conduit", "jack_o_lantern"),
		// Of the furniture mods: what belongs into a room, whichever of them it is from.
		INDOORS = Set.of("lamp", "curtain", "blinds", "shutter", "bookstack");

	public final String title, icon, about;
	/** A few typical things, by the name of the item, to show as pictures. */
	public final List<String> examples;

	Group(String title, String icon, String about, String... examples) { this.title = title; this.icon = icon; this.about = about; this.examples = List.of(examples); }

	/** @param id like "minecraft:oak_planks" @return empty = no licence needed */
	public static Optional<Group> of(String id) {
		int colon = id.indexOf(':');
		String mod = colon < 0 ? "minecraft" : id.substring(0, colon), name = id.substring(colon + 1);
		if (Furniture.is(mod) && !name.isEmpty()) return Optional.of(furniture(mod, name));
		// Things of other mods, and the money mod's own ones, are nobody's business.
		return mod.equals("minecraft") ? Optional.ofNullable(find(name)) : Optional.empty();
	}

	/** By the name of the mod and not by a list, so nothing is forgotten when it gets new pieces. */
	private static Group furniture(String mod, String name) {
		if (List.of(name.split("_")).stream().anyMatch(INDOORS::contains)) return LIGHTS;
		return switch (mod) { case "mcwwindows" -> GLASS; case "beautify" -> PLANTS; default -> LIGHTS; };
	}

	private static Group find(String id) {
		Set<String> words = new HashSet<>(List.of(id.split("_")));
		String last = id.substring(id.lastIndexOf('_') + 1);
		// The order matters: what a thing is for comes before what it is made of or where it is from.
		if (id.equals("enchanted_book")) return BOOKS;
		if (id.equals("elytra") || id.startsWith("firework_")) return ROCKETS;
		if (BREWED.contains(id)) return POTIONS;
		if (id.endsWith("_spawn_egg") || FARM.contains(id) || last.equals("wool") || last.equals("harness") || id.endsWith("_horse_armor") || id.endsWith("_nautilus_armor")) return ANIMALS;
		if (GEAR.contains(last) || KIT.contains(id)) return TOOLS;
		if (WIRED.contains(id) || last.equals("minecart") || last.equals("rail")) return REDSTONE;
		if (MEALS.contains(id) || id.startsWith("cooked_") || last.equals("stew") || last.equals("soup")) return FOOD;
		if (LIT.contains(last) && !id.equals("moss_carpet") && !id.equals("pale_moss_carpet") || id.equals("sea_lantern") || HOUSE.contains(id) || id.endsWith("_copper_chest")) return LIGHTS;
		if (GROWN.contains(id) || DECOR.contains(id) || last.equals("banner") || id.endsWith("_banner_pattern") || id.endsWith("_pottery_sherd") || id.endsWith("_golem_statue")) return PLANTS;
		if (HELL.contains(id) || words.stream().anyMatch(HELLISH::contains)) return NETHER;
		if (words.stream().anyMatch(FAR::contains)) return END;
		if (last.equals("terracotta") || last.equals("concrete") || last.equals("dye") || words.contains("glass") || id.endsWith("_concrete_powder")) return GLASS;
		if (id.equals("stick") || id.equals("ladder") || id.equals("bowl") || id.equals("scaffolding") || words.stream().anyMatch(WOODS::contains) && SAWN.contains(last)) return WOOD;
		if (words.stream().anyMatch(GREEN::contains) && !id.equals("grass_block")) return PLANTS;
		// Ores belong to whoever digs them.
		if (!last.equals("ore") && !id.equals("resin_clump") && !id.equals("prismarine_shard") && !id.equals("prismarine_crystals") && (words.stream().anyMatch(STONES::contains) || id.equals("packed_mud"))) return STONE;
		return null;
	}
}
