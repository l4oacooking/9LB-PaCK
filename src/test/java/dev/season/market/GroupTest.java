package dev.season.market;

import static dev.season.market.Group.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class GroupTest {
	private static void in(Group g, String... items) { for (String i : items) assertEquals(Optional.of(g), Group.of("minecraft:" + i), i); }
	private static void free(String... items) { for (String i : items) assertEquals(Optional.empty(), Group.of("minecraft:" + i), i); }

	@Test void thereAreFourteen() { assertEquals(14, Group.values().length); }

	@Test void typicalThings() {
		in(WOOD, "oak_log", "stripped_dark_oak_wood", "pale_oak_planks", "bamboo_mosaic_stairs", "cherry_door", "oak_button", "birch_hanging_sign", "bamboo_chest_raft", "stick");
		in(STONE, "stone", "cobblestone_wall", "polished_deepslate_slab", "smooth_red_sandstone", "bricks", "brick", "prismarine_stairs", "dark_prismarine_slab", "mud_bricks", "tuff_brick_wall", "resin_bricks");
		in(GLASS, "glass", "tinted_glass", "lime_stained_glass_pane", "magenta_dye", "black_concrete_powder", "white_concrete", "red_glazed_terracotta", "terracotta", "glass_bottle");
		in(FOOD, "bread", "cooked_beef", "golden_carrot", "enchanted_golden_apple", "rabbit_stew", "beetroot_soup", "potato", "cake", "cod");
		in(ANIMALS, "egg", "cow_spawn_egg", "blue_wool", "leather", "honey_bottle", "saddle", "diamond_horse_armor", "milk_bucket", "red_harness", "ender_dragon_spawn_egg");
		in(BOOKS, "enchanted_book");
		in(POTIONS, "potion", "splash_potion", "tipped_arrow", "experience_bottle");
		in(TOOLS, "netherite_pickaxe", "copper_spear", "leather_boots", "bow", "arrow", "shield", "trident", "netherite_upgrade_smithing_template", "lava_bucket");
		in(REDSTONE, "redstone", "sticky_piston", "hopper", "powered_rail", "chest_minecart", "tnt", "stone_button", "trapped_chest");
		in(ROCKETS, "elytra", "firework_rocket", "firework_star");
		in(NETHER, "quartz_block", "netherite_ingot", "crimson_planks", "warped_door", "soul_sand", "blaze_rod", "wither_skeleton_skull", "nether_star", "ancient_debris", "smooth_basalt", "polished_blackstone_brick_stairs", "nether_brick");
		in(END, "end_stone_bricks", "purple_shulker_box", "shulker_shell", "ender_pearl", "dragon_head", "purpur_pillar", "popped_chorus_fruit", "end_rod");
		in(PLANTS, "oak_sapling", "flowering_azalea_leaves", "red_tulip", "brain_coral_fan", "bamboo", "pale_moss_block", "moss_carpet", "painting", "white_banner", "wither_rose", "beetroot_seeds", "angler_pottery_sherd");
		in(LIGHTS, "lantern", "soul_torch", "waxed_copper_bulb", "pink_bed", "white_carpet", "candle", "oak_shelf", "bookshelf", "chest", "ochre_froglight", "crafting_table", "iron_chain");
	}

	/** Whoever sells one of them may sell all of them. */
	@Test void familiesStayTogether() {
		for (String wood : new String[] { "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak" })
			for (String what : new String[] { "log", "wood", "planks", "stairs", "slab", "fence", "fence_gate", "door", "trapdoor", "button", "pressure_plate", "sign", "hanging_sign", "boat", "chest_boat" }) in(WOOD, wood + "_" + what);
		for (String wood : new String[] { "crimson", "warped" }) for (String what : new String[] { "stem", "hyphae", "planks", "stairs", "slab", "fence", "fence_gate", "door", "trapdoor", "button", "pressure_plate", "sign", "hanging_sign", "fungus", "roots", "nylium" }) in(NETHER, wood + "_" + what);
		for (String c : new String[] { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" }) {
			in(GLASS, c + "_dye", c + "_concrete", c + "_concrete_powder", c + "_terracotta", c + "_glazed_terracotta", c + "_stained_glass", c + "_stained_glass_pane");
			in(ANIMALS, c + "_wool", c + "_harness");
			in(LIGHTS, c + "_bed", c + "_carpet", c + "_candle");
			in(PLANTS, c + "_banner");
			in(END, c + "_shulker_box");
		}
		for (String m : new String[] { "wooden", "stone", "copper", "iron", "golden", "diamond", "netherite" }) for (String t : new String[] { "sword", "pickaxe", "axe", "shovel", "hoe", "spear" }) in(TOOLS, m + "_" + t);
		for (String s : new String[] { "", "exposed_", "weathered_", "oxidized_", "waxed_", "waxed_exposed_", "waxed_weathered_", "waxed_oxidized_" }) in(LIGHTS, s + "copper_lantern", s + "copper_chain", s + "copper_bars", s + "copper_bulb", s + "copper_chest");
	}

	@Test void oddNamesDoNoHarm() {
		for (String s : new String[] { "", ":", "minecraft:", "_", "minecraft:_", "minecraft:something_new", "a:b:c" }) assertEquals(Optional.empty(), Group.of(s), s);
	}

	@Test void rawThingsAreFree() {
		free("diamond", "iron_ingot", "raw_copper", "coal", "deepslate_iron_ore", "redstone_ore", "sand", "gravel", "dirt", "grass_block", "clay_ball", "wheat", "string", "bone", "gunpowder", "slime_ball", "music_disc_cat", "book", "obsidian", "totem_of_undying", "prismarine_shard", "resin_clump");
	}

	@Test void thingsOfOtherModsAreFree() {
		assertEquals(Optional.empty(), Group.of("groovebox:oak_table"));
		assertEquals(Optional.empty(), Group.of("season:market_stall"));
		assertEquals(Optional.empty(), Group.of("season:market_display"));
	}

	/** The furniture mods of the pack: selling a chair needs the same licence as selling a bed. */
	@Test void furnitureOfOtherModsNeedsALicence() {
		for (String s : new String[] { "mcwfurnitures:oak_chair", "mcwfurnitures:stripped_oak_glass_table", "mcwfurnitures:cyan_couch", "mcwfurnitures:cabinet_door", "mcwlights:iron_chandelier", "mcwlights:white_paper_lamp", "mcwlights:oak_tiki_torch",
			"mcwwindows:red_curtain", "mcwwindows:oak_curtain_rod", "mcwwindows:oak_blinds", "mcwwindows:oak_louvered_shutter", "beautify:lamp_candelabra_red", "beautify:bookstack", "beautify:oak_blinds" }) assertEquals(Optional.of(LIGHTS), Group.of(s), s);
		for (String s : new String[] { "mcwwindows:oak_window", "mcwwindows:red_mosaic_glass_pane", "mcwwindows:oak_plank_parapet", "mcwwindows:window_base" }) assertEquals(Optional.of(GLASS), Group.of(s), s);
		for (String s : new String[] { "beautify:hanging_pot", "beautify:oak_trellis", "beautify:rope", "beautify:oak_picture_frame" }) assertEquals(Optional.of(PLANTS), Group.of(s), s);
		for (String s : new String[] { "mcwfurnitures:", "mcwfurnitures", "other_mod:oak_chair" }) assertEquals(Optional.empty(), Group.of(s), s);
	}

	@Test void everyGroupShowsThingsOfItsOwn() {
		for (Group g : Group.values()) {
			assertFalse(g.examples.isEmpty());
			in(g, g.examples.toArray(String[]::new));
			in(g, g.icon);
		}
	}
}
