package dev.season.museum;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The wings of the museum and everything they collect: "thing what the finder gets, ...". Without Minecraft, so that it can be tested.
 * Things without a mod's name are Minecraft's. Something behind a slash is a variant, see {@link Kinds}.
 */
public enum Wing {
	ORES("Ores", "What pickaxes find", "deepslate_diamond_ore", """
		coal 20, flint 20, clay_ball 20, raw_copper 20, raw_iron 20, raw_gold 50, redstone 50, lapis_lazuli 50, amethyst_shard 50, emerald 150, diamond 150, calcite 20, tuff 20, pointed_dripstone 20, obsidian 50,
		glow_lichen 50, amethyst_cluster 100, coal_ore 50, copper_ore 50, iron_ore 50, gold_ore 100, redstone_ore 100, lapis_ore 100, diamond_ore 200, emerald_ore 400, deepslate_coal_ore 400, deepslate_diamond_ore 200,
		deepslate_emerald_ore 1000, sculk 100, sculk_sensor 100, sculk_shrieker 200, echo_shard 400"""),
	NETHER("The Nether", "From the hot side of the portal", "blaze_powder", """
		netherrack 20, soul_sand 20, magma_block 20, basalt 20, quartz 20, glowstone_dust 20, nether_wart 50, crimson_fungus 50, warped_fungus 50, weeping_vines 50, twisting_vines 50, shroomlight 50, magma_cream 50,
		blaze_rod 100, ghast_tear 150, crying_obsidian 50, gilded_blackstone 100, dried_ghast 200, ancient_debris 400, netherite_ingot 700, wither_rose 400, nether_star 2000"""),
	END("The End", "From the islands in the dark", "ender_eye", """
		ender_pearl 50, ender_eye 50, end_stone 50, chorus_fruit 50, popped_chorus_fruit 50, chorus_flower 100, purpur_block 50, end_rod 100, ender_chest 100, dragon_breath 200, end_crystal 200, shulker_shell 200,
		shulker_box 200, elytra 1000, dragon_egg 2000"""),
	PLANTS("Plants", "Flowers and other green things", "poppy", """
		dandelion 20, poppy 20, oxeye_daisy 20, cornflower 20, azure_bluet 20, allium 50, blue_orchid 50, lily_of_the_valley 50, red_tulip 50, orange_tulip 50, white_tulip 50, pink_tulip 50, sunflower 50, lilac 20,
		rose_bush 20, peony 20, pink_petals 50, wildflowers 20, lily_pad 20, cactus_flower 50, firefly_bush 50, flowering_azalea 50, open_eyeblossom 100, pale_hanging_moss 50, spore_blossom 100, big_dripleaf 50,
		cherry_sapling 50, mangrove_propagule 50, pale_oak_sapling 100, bamboo 50, cocoa_beans 50, torchflower 200, pitcher_plant 200"""),
	SEA("The sea", "What lives and lies in the water", "nautilus_shell", """
		kelp 20, seagrass 20, cod 20, salmon 20, tropical_fish 50, pufferfish 50, ink_sac 20, glow_ink_sac 50, sea_pickle 50, tube_coral 50, brain_coral 50, bubble_coral 50, fire_coral 50, horn_coral 50, prismarine_shard 50,
		prismarine_crystals 100, wet_sponge 150, turtle_scute 100, nautilus_shell 100, axolotl_bucket 100, tadpole_bucket 50, heart_of_the_sea 400, conduit 700, trident 1000"""),
	CREATURES("Creatures", "What animals and monsters leave behind", "egg", """
		feather 20, leather 20, string 20, bone 20, gunpowder 20, rotten_flesh 20, spider_eye 20, egg 20, blue_egg 50, brown_egg 50, slime_ball 50, honeycomb 50, resin_clump 50, armadillo_scute 50, rabbit_hide 50, rabbit_foot 100,
		phantom_membrane 100, breeze_rod 100, frogspawn 50, ochre_froglight 100, verdant_froglight 100, pearlescent_froglight 100, turtle_egg 100, sniffer_egg 400, ominous_bottle 200, totem_of_undying 400"""),
	DISCS("Discs", "Every record ever pressed", "music_disc_cat", """
		music_disc_13 100, music_disc_cat 100, music_disc_blocks 200, music_disc_chirp 200, music_disc_far 200, music_disc_mall 200, music_disc_mellohi 200, music_disc_stal 200, music_disc_strad 200, music_disc_ward 200,
		music_disc_11 200, music_disc_wait 200, music_disc_otherside 400, music_disc_relic 400, music_disc_5 700, music_disc_pigstep 700, music_disc_creator 700, music_disc_creator_music_box 400, music_disc_precipice 400,
		music_disc_tears 400, music_disc_lava_chicken 400"""),
	HEADS("Trophies", "Heads, and things with a story of this season", "skeleton_skull", """
		skeleton_skull 200, zombie_head 200, creeper_head 200, piglin_head 200, wither_skeleton_skull 400, dragon_head 700, season:jobs_trophy 200, season:rubber_duck 50, season:concert_ticket 50, season:museum_treasure_map 50"""),
	MUSIC("Music", "Horns and other loud things", "note_block", """
		note_block 20, jukebox 50, bell 50, goat_horn/ponder_goat_horn 100, goat_horn/sing_goat_horn 100, goat_horn/seek_goat_horn 100, goat_horn/feel_goat_horn 100, goat_horn/admire_goat_horn 200, goat_horn/call_goat_horn 200,
		goat_horn/yearn_goat_horn 200, goat_horn/dream_goat_horn 200"""),
	FOOD("Food", "One of each, please do not eat", "cake", """
		apple 20, bread 20, cookie 20, cake 20, pumpkin_pie 20, baked_potato 20, poisonous_potato 50, sweet_berries 20, glow_berries 50, melon_slice 20, dried_kelp 20, mushroom_stew 20, beetroot_soup 20, rabbit_stew 50,
		suspicious_stew 50, cooked_beef 20, cooked_porkchop 20, cooked_mutton 20, cooked_chicken 20, honey_bottle 50, golden_carrot 50, golden_apple 100, enchanted_golden_apple 700"""),
	BANNERS("Banners", "Flags, shields and their patterns", "white_banner", """
		white_banner 20, shield 20, painting 20, field_masoned_banner_pattern 50, bordure_indented_banner_pattern 50, flower_banner_pattern 50, creeper_banner_pattern 200, globe_banner_pattern 100, piglin_banner_pattern 200,
		skull_banner_pattern 400, flow_banner_pattern 200, guster_banner_pattern 200, mojang_banner_pattern 700"""),
	OLD("Old times", "Dug out with a brush, piece by piece", "decorated_pot", """
		brush 20, decorated_pot 50, angler_pottery_sherd 100, archer_pottery_sherd 100, arms_up_pottery_sherd 100, blade_pottery_sherd 100, brewer_pottery_sherd 100, burn_pottery_sherd 100, danger_pottery_sherd 100,
		explorer_pottery_sherd 100, flow_pottery_sherd 100, friend_pottery_sherd 100, guster_pottery_sherd 100, heart_pottery_sherd 100, heartbreak_pottery_sherd 100, howl_pottery_sherd 100, miner_pottery_sherd 100,
		mourner_pottery_sherd 100, plenty_pottery_sherd 100, prize_pottery_sherd 100, scrape_pottery_sherd 100, sheaf_pottery_sherd 100, shelter_pottery_sherd 100, skull_pottery_sherd 100, snort_pottery_sherd 100"""),
	TREASURES("Treasures", "Rare work from old ruins", "mace", """
		spyglass 50, clock 50, recovery_compass 400, trial_key 100, ominous_trial_key 200, heavy_core 1000, mace 700, beacon 1000, netherite_upgrade_smithing_template 400, coast_armor_trim_smithing_template 200,
		dune_armor_trim_smithing_template 200, wild_armor_trim_smithing_template 200, sentry_armor_trim_smithing_template 200, rib_armor_trim_smithing_template 200, snout_armor_trim_smithing_template 200,
		bolt_armor_trim_smithing_template 200, flow_armor_trim_smithing_template 200, tide_armor_trim_smithing_template 400, eye_armor_trim_smithing_template 400, vex_armor_trim_smithing_template 400,
		ward_armor_trim_smithing_template 400, spire_armor_trim_smithing_template 400, wayfinder_armor_trim_smithing_template 400, raiser_armor_trim_smithing_template 400, shaper_armor_trim_smithing_template 400,
		host_armor_trim_smithing_template 400, silence_armor_trim_smithing_template 2000""");

	public final String title, about;
	/** The thing on the wing's door, one of Minecraft's. */
	public final String icon;
	public final List<Exhibit> things;

	Wing(String title, String about, String icon, String list) {
		this.title = title;
		this.about = about;
		this.icon = icon;
		List<Exhibit> all = new ArrayList<>();
		for (String one : list.split(",")) {
			String[] part = one.strip().split(" ");
			all.add(new Exhibit(part[0].contains(":") ? part[0] : "minecraft:" + part[0], this, Long.parseLong(part[1])));
		}
		things = List.copyOf(all);
	}

	/** Those of these ids that belong here. */
	public int count(Set<String> ids) { Set<String> mine = new HashSet<>(); for (Exhibit e : things) if (ids.contains(e.id())) mine.add(e.id()); return mine.size(); }
}
