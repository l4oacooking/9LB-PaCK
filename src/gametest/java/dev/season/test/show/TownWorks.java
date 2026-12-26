package dev.season.test.show;

import net.minecraft.world.level.block.Rotation;

/** The buildings of the town. Each one looks south, its zero is the middle of its front at the height of the first block above the ground. */
final class TownWorks {
	private TownWorks() {}

	static final String PAVING = "stone_bricks|stone_bricks|stone_bricks|cobblestone|andesite|andesite|polished_andesite|cracked_stone_bricks|gravel";
	static final String ROAD = "dirt_path|dirt_path|dirt_path|gravel|coarse_dirt|packed_mud";
	static final Rotation WEST = Rotation.CLOCKWISE_90, EAST = Rotation.COUNTERCLOCKWISE_90, NORTH = Rotation.CLOCKWISE_180;

	/** @param base ground floor @param post corners @param plaster upper walls @param beam a stripped log @param roof and trim: families with stairs and slabs @param wood of doors and trapdoors @param flowers for the boxes */
	record Style(String base, String post, String plaster, String beam, String roof, String trim, String wood, String planks, String flowers) {}
	static final Style RED = new Style("stone_bricks|stone_bricks|cobblestone|andesite", "stripped_dark_oak_log", "white_terracotta|white_terracotta|calcite", "stripped_dark_oak_log", "mangrove", "dark_oak", "dark_oak", "spruce_planks", "potted_red_tulip|potted_poppy|potted_white_tulip");
	static final Style WARM = new Style("bricks|bricks|bricks|granite", "spruce_log", "smooth_sandstone|smooth_sandstone|birch_planks", "stripped_spruce_log", "spruce", "dark_oak", "spruce", "oak_planks", "potted_oxeye_daisy|potted_cornflower|potted_blue_orchid");
	static final Style SLATE = new Style("cobblestone|stone_bricks|mossy_cobblestone", "stripped_oak_log", "mud_bricks|packed_mud|mud_bricks", "stripped_oak_log", "deepslate_tile", "spruce", "oak", "spruce_planks", "potted_allium|potted_pink_tulip|potted_azure_bluet");
	static final Style PINK = new Style("polished_diorite|diorite|calcite", "stripped_cherry_log", "calcite|white_terracotta", "stripped_cherry_log", "brick", "cherry", "cherry", "cherry_planks", "potted_pink_tulip|potted_orange_tulip|potted_dandelion");

	private static String full(String family) { return switch (family) { case "deepslate_tile" -> "deepslate_tiles"; case "brick" -> "bricks"; default -> family + "_planks"; }; }

	/** A roof over the walls from (x0, z0) to (x1, z1), whose lowest row lies at y. along: the ridge runs from front to back, so the front has a gable. */
	static void roof(TownKit k, Style s, int x0, int z0, int x1, int z1, int y, boolean along) {
		int a0 = along ? x0 : z0, a1 = along ? x1 : z1, b0 = (along ? z0 : x0) - 1, b1 = (along ? z1 : x1) + 1;
		String up = along ? "east" : "south", down = along ? "west" : "north";
		for (int i = 0; ; i++) {
			int lo = a0 - 1 + i, hi = a1 + 1 - i, h = y + i;
			if (lo > hi) break;
			for (int b = b0; b <= b1; b++) {
				boolean edge = b == b0 || b == b1;
				String family = edge ? s.trim : s.roof;
				if (lo == hi) { lay(k, along, lo, h, b, family + "_slab"); if (edge) lay(k, along, lo, h - 1, b, full(s.trim)); continue; }
				lay(k, along, lo, h, b, family + "_stairs[facing=" + up + "]");
				lay(k, along, hi, h, b, family + "_stairs[facing=" + down + "]");
				// The board below the edge makes it thicker.
				if (edge && i > 0) { lay(k, along, lo, h - 1, b, s.trim + "_stairs[half=top,facing=" + down + "]"); lay(k, along, hi, h - 1, b, s.trim + "_stairs[half=top,facing=" + up + "]"); }
				if (!edge && i > 0 && (b == b0 + 1 || b == b1 - 1)) for (int a = lo + 1; a < hi; a++) lay(k, along, a, h, b, a == (a0 + a1) / 2 && (a0 + a1) % 2 == 0 ? s.beam + "[axis=y]" : s.plaster);
				else if (!edge && i > 0) for (int a = lo + 1; a < hi; a++) lay(k, along, a, h, b, "air");
			}
			if (hi - lo == 1) break;
		}
		// A small window in both gables.
		int m = (a0 + a1) / 2;
		for (int b : new int[] { b0 + 1, b1 - 1 }) lay(k, along, m, y + 2, b, "glass_pane");
	}
	private static void lay(TownKit k, boolean along, int a, int y, int b, String what) { if (along) k.put(a, y, b, what); else k.put(b, y, a, what); }

	/** A house of two floors: stone below, timber above, which stands out over the door by one block. */
	static void house(TownKit k, Style s, int hw, int d, boolean along, boolean chimney) {
		int back = -d + 1;
		k.fill(-hw, -3, back, hw, -1, 0, "cobblestone|stone_bricks|andesite");
		k.fill(-hw, 0, back, hw, 6, 1, "air");
		k.fill(-hw + 1, -1, back + 1, hw - 1, -1, -1, s.planks);
		k.ring(-hw, 0, back, hw, 3, 0, s.base);
		k.posts(-hw, 0, back, hw, 3, 0, s.post);
		// The floor between, seen from below at the front.
		k.fill(-hw, 4, back, hw, 4, 1, s.planks);
		k.fill(-hw, 4, 1, hw, 4, 1, s.beam + "[axis=x]");
		k.fill(-hw, 4, back, hw, 4, back, s.beam + "[axis=x]");
		k.fill(-hw, 4, back, -hw, 4, 1, s.beam + "[axis=z]");
		k.fill(hw, 4, back, hw, 4, 1, s.beam + "[axis=z]");
		k.ring(-hw, 5, back, hw, 6, 1, s.plaster);
		k.ring(-hw, 7, back, hw, 7, 1, s.beam + "[axis=x]");
		k.fill(-hw, 7, back + 1, -hw, 7, 0, s.beam + "[axis=z]");
		k.fill(hw, 7, back + 1, hw, 7, 0, s.beam + "[axis=z]");
		k.posts(-hw, 5, back, hw, 6, 1, s.post);
		// The door with a lamp beside it.
		k.put(0, 0, 0, s.wood + "_door[half=lower,facing=north]").put(0, 1, 0, s.wood + "_door[half=upper,facing=north]").put(0, 2, 0, s.beam + "[axis=x]").put(-1, 2, 0, s.beam + "[axis=x]").put(1, 2, 0, s.beam + "[axis=x]");
		k.put(1, 3, 1, "lantern[hanging=true]");
		k.put(-hw, 3, 1, s.trim + "_stairs[half=top,facing=north]").put(hw, 3, 1, s.trim + "_stairs[half=top,facing=north]");
		// Windows below, with shutters and a sill.
		for (int side : new int[] { -1, 1 }) {
			int x = side * (hw - 1);
			k.fill(x, 1, 0, x, 2, 0, "glass_pane");
			if (hw > 3) k.fill(x - side, 1, 0, x - side, 2, 0, "glass_pane");
			k.fill(x + side, 1, 1, x + side, 2, 1, s.wood + "_trapdoor[facing=south,open=true]");
			k.put(x, 0, 1, s.trim + "_stairs[half=top,facing=north]").put(x, 1, 1, "_|" + s.flowers);
		}
		// Windows above, with flowers below them.
		int[][] wide = hw <= 3 ? new int[][] { { -1, 1 } } : new int[][] { { -2, -1 }, { 1, 2 } };
		if (hw > 3) k.fill(0, 5, 1, 0, 6, 1, s.post);
		for (int[] w : wide) {
			k.fill(w[0], 5, 1, w[1], 6, 1, "glass_pane");
			k.fill(w[0], 4, 2, w[1], 4, 2, s.wood + "_trapdoor[facing=south,half=top]");
			k.fill(w[0], 5, 2, w[1], 5, 2, s.flowers);
			for (int e = 0; e < 2; e++) k.fill(w[e] + (e == 0 ? -1 : 1), 5, 2, w[e] + (e == 0 ? -1 : 1), 6, 2, s.wood + "_trapdoor[facing=south,open=true]");
		}
		// The sides: posts and a window in every second field.
		for (int side : new int[] { -1, 1 }) for (int z = back + 2; z <= -1; z += 3) {
			int x = side * hw;
			k.fill(x, 5, z, x, 6, z, "glass_pane").put(x, 1, z, "glass_pane").put(x, 2, z, "glass_pane");
			if (z + 2 <= 0) k.fill(x, 5, z + 1, x, 6, z + 1, s.post);
			k.put(x + side, 4, z, s.wood + "_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",half=top]").put(x + side, 5, z, s.flowers);
		}
		roof(k, s, -hw, back, hw, 1, 7, along);
		// Light, so that the windows shine.
		for (int z = back + 2; z <= -1; z += 3) k.put(0, 4, z, "glowstone").put(0, 7, z, "glowstone").put(0, 6, z, "air");
		if (chimney) {
			int x = hw + 1, z = back + 2, top = 7 + (along ? hw : (d + 1) / 2) + 2;
			k.fill(x, 0, z, x, 2, z + 1, "bricks|bricks|granite").fill(x, 3, z, x, top, z, "bricks").put(x, 3, z + 1, "brick_stairs[facing=north]");
			k.put(x, top + 1, z, "campfire[lit=true]");
			k.put(x + 1, top + 1, z, "spruce_trapdoor[facing=east,open=true]").put(x - 1, top + 1, z, "spruce_trapdoor[facing=west,open=true]").put(x, top + 1, z + 1, "spruce_trapdoor[facing=south,open=true]").put(x, top + 1, z - 1, "spruce_trapdoor[facing=north,open=true]");
		}
	}

	/** The bank: a temple of money with six pillars, copper roof and a vault that one can see from the door. The floor inside is 2 above the ground. */
	static void bank(TownKit k) {
		k.fill(-9, -3, -13, 9, -1, 4, "stone_bricks");
		k.fill(-9, 0, -13, 9, 0, 4, "stone_bricks|stone_bricks|andesite|stone_bricks");
		k.fill(-9, 1, -13, 9, 1, 4, "polished_andesite");
		k.fill(-7, 1, -11, 7, 1, 3, "polished_andesite|polished_diorite");
		for (int x = -7; x <= 7; x++) for (int z = -11; z <= 3; z++) k.put(x, 1, z, (x + z & 1) == 0 ? "polished_diorite" : "polished_andesite");
		// Steps with a lamp on each side.
		k.fill(-6, 0, 5, 6, 0, 5, "stone_bricks").fill(-6, 1, 5, 6, 1, 5, "stone_brick_stairs[facing=north]").fill(-6, 0, 6, 6, 0, 6, "stone_brick_stairs[facing=north]");
		for (int s : new int[] { -1, 1 }) {
			k.fill(s * 7, 0, 5, s * 8, 1, 6, "stone_bricks|chiseled_stone_bricks").fill(s * 7, 2, 5, s * 8, 2, 6, "polished_andesite_slab");
			k.put(s * 7, 2, 6, "polished_andesite").put(s * 7, 3, 6, "stone_brick_wall").put(s * 7, 4, 6, "stone_brick_wall").put(s * 7, 5, 6, "lantern");
			k.put(s * 8, 2, 5, "moss_block").put(s * 8, 3, 5, "flowering_azalea_leaves[persistent=true]").put(s * 7, 2, 5, "moss_block").put(s * 7, 3, 5, "azalea_leaves[persistent=true]").put(s * 8, 2, 6, "moss_block").put(s * 8, 3, 6, "azalea_leaves[persistent=true]");
		}
		// Walls: pillars with walls set back between them.
		k.fill(-8, 2, -12, 8, 7, 0, "air");
		for (int s : new int[] { -1, 1 }) {
			k.fill(s * 7, 2, -12, s * 7, 6, 0, "calcite|calcite|smooth_quartz");
			for (int z = 0; z >= -12; z -= 3) k.fill(s * 8, 3, z, s * 8, 5, z, "quartz_pillar").put(s * 8, 2, z, "chiseled_quartz_block").put(s * 8, 6, z, "chiseled_quartz_block");
			for (int z = -1; z >= -11; z -= 3) for (int i = 0; i < 2; i++) {
				k.fill(s * 7, 3, z - i, s * 7, 5, z - i, "glass_pane").put(s * 8, 2, z - i, "smooth_quartz_slab");
				k.put(s * 8, 6, z - i, "quartz_stairs[half=top,facing=" + (i == 0 ? "south" : "north") + "]");
			}
		}
		for (int z : new int[] { 0, -12 }) {
			k.fill(-7, 2, z, 7, 6, z, "calcite|calcite|smooth_quartz");
			for (int x : new int[] { -5, -2, 2, 5 }) k.fill(x, 3, z, x, 5, z, "quartz_pillar").put(x, 2, z, "chiseled_quartz_block").put(x, 6, z, "chiseled_quartz_block");
		}
		for (int s : new int[] { -1, 1 }) for (int x : new int[] { 3, 4, 6, 7 }) k.fill(s * x, 3, 0, s * x, 5, 0, "glass_pane");
		k.fill(-1, 2, 0, 1, 5, 0, "air").put(-1, 5, 0, "quartz_stairs[half=top,facing=west]").put(1, 5, 0, "quartz_stairs[half=top,facing=east]").put(0, 6, 0, "gold_block");
		// The porch: six pillars with arches between them.
		for (int x : new int[] { -8, -5, -2, 2, 5, 8 }) {
			k.put(x, 2, 4, "chiseled_quartz_block").fill(x, 3, 4, x, 5, 4, "quartz_pillar").put(x, 6, 4, "chiseled_quartz_block");
			if (x > -8) k.put(x - 1, 6, 4, "quartz_stairs[half=top,facing=east]");
			if (x < 8) k.put(x + 1, 6, 4, "quartz_stairs[half=top,facing=west]");
		}
		for (int s : new int[] { -1, 1 }) k.put(s * 8, 6, 3, "quartz_stairs[half=top,facing=south]").put(s * 8, 6, 1, "quartz_stairs[half=top,facing=north]");
		k.fill(-8, 7, -12, 8, 7, 4, "smooth_quartz").ring(-8, 7, -12, 8, 7, 4, "quartz_bricks");
		for (int x : new int[] { -7, -5, -3, 3, 5, 7 }) k.put(x, 7, 4, "chiseled_quartz_block");
		k.fill(-2, 7, 4, 2, 7, 4, "gold_block").fill(-1, 7, 4, 1, 7, 4, "raw_gold_block|gold_block");
		for (int x : new int[] { -6, -3, 3, 6 }) k.put(x, 6, 2, "lantern[hanging=true]");
		// The ledge, and the roof, half a block higher with every step to the middle.
		k.fill(-9, 8, -13, 9, 8, 5, "smooth_quartz_slab[type=top]").fill(-8, 8, -12, 8, 8, 4, "smooth_quartz");
		for (int x = -9; x <= 9; x++) {
			int n = 9 - Math.abs(x), y = 9 + n / 2;
			for (int z = -13; z <= 5; z++) {
				boolean edge = z == 5 || z == -13;
				if (z == 4 || z == -12) k.fill(x, 9, z, x, y, z, "quartz_bricks");
				k.put(x, y, z, edge ? n % 2 == 0 ? "smooth_quartz_slab" : "smooth_quartz" : n % 2 == 0 ? "oxidized_cut_copper_slab" : "oxidized_cut_copper|oxidized_cut_copper|weathered_cut_copper");
				if (n % 2 == 0 && n > 0 && !edge) k.put(x, y - 1, z, "oxidized_cut_copper");
			}
		}
		// The great coin.
		k.fill(-1, 10, 4, 1, 10, 4, "gold_block").put(0, 9, 4, "gold_block").put(0, 11, 4, "gold_block").put(0, 10, 4, "raw_gold_block");
		inside(k);
	}

	private static void inside(TownKit k) {
		k.fill(-6, 7, -11, 6, 7, -1, "dark_oak_planks");
		for (int z : new int[] { -3, -7, -10 }) k.fill(-6, 7, z, 6, 7, z, "stripped_dark_oak_log[axis=x]");
		// Panels, so that it looks like an old bank.
		for (int s : new int[] { -1, 1 }) for (int z = -11; z <= -1; z++) if (!k.get(s * 7, 3, z).is(net.minecraft.world.level.block.Blocks.GLASS_PANE)) k.fill(s * 6, 2, z, s * 6, 6, z, "stripped_dark_oak_log[axis=y]");
		k.fill(-1, 2, -5, 1, 2, 3, "red_carpet").fill(-5, 2, -5, 5, 2, -5, "red_carpet");
		for (int x : new int[] { -3, 3 }) for (int z : new int[] { -4 }) {
			k.put(x, 6, z, "iron_chain").put(x, 5, z, "lantern[hanging=true]");
			for (int[] a : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) k.put(x + a[0], 6, z + a[1], "lantern[hanging=true]");
		}
		// The long counter; the mod's own ones come into the gaps at x -4, -2, 0, 2 and 4.
		for (int x = -5; x <= 5; x += 2) k.put(x, 2, -7, "stripped_dark_oak_log").put(x, 3, -7, x == -1 || x == 1 ? "air" : x == -3 || x == 3 ? "potted_azalea_bush" : "lantern");
		k.fill(-6, 2, -7, -6, 3, -7, "dark_oak_planks").fill(6, 2, -7, 6, 3, -7, "dark_oak_planks");
		// The vault behind it.
		k.fill(-6, 2, -11, 6, 6, -11, "polished_deepslate").fill(-6, 2, -11, -3, 5, -11, "gold_block|gold_block|raw_gold_block").fill(3, 2, -11, 6, 5, -11, "gold_block|diamond_block|emerald_block|iron_block|gold_block");
		k.fill(-6, 2, -10, -3, 5, -10, "iron_bars").fill(3, 2, -10, 6, 5, -10, "iron_bars");
		k.fill(-2, 2, -11, 2, 6, -11, "polished_deepslate").fill(-1, 2, -11, 1, 6, -11, "iron_block").fill(-2, 3, -11, 2, 5, -11, "iron_block").put(0, 4, -11, "copper_block");
		k.put(0, 4, -10, "iron_trapdoor[facing=south,open=true]").put(-1, 4, -10, "lever[face=wall,facing=south]").put(1, 4, -10, "lever[face=wall,facing=south]");
		k.put(-2, 6, -10, "lantern[hanging=true]").put(2, 6, -10, "lantern[hanging=true]");
		k.put(-5, 2, -9, "barrel[facing=up]").put(5, 2, -9, "barrel[facing=up]").put(5, 3, -9, "potted_bamboo").put(-5, 3, -9, "candle[candles=3,lit=true]");
		// Where one waits.
		for (int s : new int[] { -1, 1 }) {
			String to = s < 0 ? "west" : "east";
			k.put(s * 5, 2, -2, "dark_oak_stairs[facing=" + to + "]").put(s * 5, 2, -3, "dark_oak_stairs[facing=" + to + "]").put(s * 5, 2, -1, "potted_azalea_bush").put(s * 5, 2, -1, "decorated_pot");
			k.put(s * 5, 5, -1, "_").put(s * 3, 5, -1, "_");
		}
	}

	/** A tower with a bell, of the same stone and copper as the bank. */
	static void tower(TownKit k) {
		k.fill(-2, -3, -4, 2, 0, 0, "stone_bricks").ring(-3, 0, -5, 3, 0, 1, "stone_brick_slab");
		k.fill(-2, 1, -4, 2, 9, 0, "stone_bricks|stone_bricks|stone_bricks|cobblestone|andesite|mossy_stone_bricks").posts(-2, 0, -4, 2, 9, 0, "polished_andesite");
		k.put(0, 0, 0, "dark_oak_door[half=lower,facing=north]").put(0, 1, 0, "dark_oak_door[half=upper,facing=north]").put(0, 2, 0, "chiseled_stone_bricks").put(1, 2, 1, "wall_torch[facing=south]").put(-1, 2, 1, "wall_torch[facing=south]");
		for (int y : new int[] { 4, 5, 7 }) { k.put(0, y, 0, "yellow_stained_glass").put(-2, y, -2, "yellow_stained_glass").put(2, y, -2, "yellow_stained_glass"); }
		k.put(0, 4, -2, "glowstone").put(0, 5, -2, "glowstone").put(0, 7, -2, "glowstone").put(-1, 4, -2, "glowstone").put(1, 4, -2, "glowstone").put(0, 4, -1, "glowstone").put(0, 7, -1, "glowstone").put(1, 7, -2, "glowstone").put(-1, 7, -2, "glowstone");
		int[][] sides = { { 0, 1 }, { 0, -1 }, { 1, 0 }, { -1, 0 } };
		for (int[] s : sides) for (int i = -2; i <= 2; i++) {
			int x = s[0] == 0 ? i : s[0] * 3, z = -2 + (s[1] == 0 ? i : s[1] * 3);
			String in = s[1] == 1 ? "north" : s[1] == -1 ? "south" : s[0] == 1 ? "west" : "east";
			k.put(x, 9, z, "stone_brick_stairs[half=top,facing=" + in + "]");
			k.put(x, 14, z, "oxidized_cut_copper_stairs[facing=" + in + "]").put(x, 13, z, "dark_oak_stairs[half=top,facing=" + in + "]");
		}
		k.posts(-3, 9, -5, 3, 9, 1, "stone_brick_slab[type=top]");
		k.fill(-3, 10, -5, 3, 10, 1, "stone_brick_slab").fill(-2, 10, -4, 2, 10, 0, "polished_andesite");
		k.fill(-2, 11, -4, 2, 13, 0, "air").posts(-2, 11, -4, 2, 13, 0, "stripped_dark_oak_log").ring(-2, 13, -4, 2, 13, 0, "stripped_dark_oak_log[axis=x]").posts(-2, 13, -4, 2, 13, 0, "stripped_dark_oak_log");
		for (int[] s : sides) for (int i = -1; i <= 1; i++) k.put(s[0] == 0 ? i : s[0] * 2, 11, -2 + (s[1] == 0 ? i : s[1] * 2), "dark_oak_fence");
		k.posts(-3, 14, -5, 3, 14, 1, "oxidized_cut_copper_slab").fill(-2, 14, -4, 2, 14, 0, "oxidized_cut_copper");
		k.put(0, 13, -2, "bell[attachment=ceiling,facing=south]").put(-1, 13, -1, "lantern[hanging=true]").put(1, 13, -3, "lantern[hanging=true]");
		for (int i = 0; i < 2; i++) {
			int w = 2 - i, y = 15 + i * 2;
			k.fill(-w, y, -2 - w, w, y, -2 + w, "oxidized_cut_copper");
			for (int a = -w; a <= w; a++) k.put(a, y + 1, -2 - w, "oxidized_cut_copper_stairs[facing=south]").put(a, y + 1, -2 + w, "oxidized_cut_copper_stairs[facing=north]").put(-w, y + 1, -2 + a, "oxidized_cut_copper_stairs[facing=east]").put(w, y + 1, -2 + a, "oxidized_cut_copper_stairs[facing=west]");
			if (w > 1) k.fill(-w + 1, y + 1, -1 - w, w - 1, y + 1, -3 + w, "oxidized_cut_copper");
		}
		k.fill(0, 18, -2, 0, 20, -2, "oxidized_cut_copper").put(0, 20, -2, "gold_block").put(0, 21, -2, "lightning_rod[facing=up]");
	}

	/** A fountain with a bowl, from which the water falls on four sides. */
	static void fountain(TownKit k) {
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d > 4.3) continue;
			k.put(x, -2, z, "stone_bricks").put(x, -1, z, d < 3.2 ? luckGlow(x, z) ? "sea_lantern" : "prismarine_bricks|prismarine|dark_prismarine" : "polished_andesite");
			k.put(x, 0, z, d < 3.2 ? "water" : "polished_andesite");
		}
		for (int[] a : new int[][] { { 3, 3 }, { 3, -3 }, { -3, 3 }, { -3, -3 } }) k.put(a[0], 0, a[1], "chiseled_stone_bricks").put(a[0], 1, a[1], "stone_brick_wall").put(a[0], 2, a[1], "lantern");
		k.put(0, 0, 0, "chiseled_stone_bricks").put(0, 1, 0, "stone_brick_wall").put(0, 2, 0, "polished_andesite").put(0, 3, 0, "chiseled_stone_bricks").put(0, 4, 0, "stone_brick_wall").put(0, 5, 0, "lantern");
		for (int[] a : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
			String in = a[0] == 1 ? "west" : a[0] == -1 ? "east" : a[1] == 1 ? "north" : "south";
			k.put(a[0], 2, a[1], "polished_andesite_stairs[half=top,facing=" + in + "]").put(a[0], 3, a[1], "water");
		}
		k.posts(-1, 2, -1, 1, 2, 1, "polished_andesite_slab[type=top]").posts(-1, 3, -1, 1, 3, 1, "polished_andesite_slab");
	}
	private static boolean luckGlow(int x, int z) { return Math.abs(x) == 2 && Math.abs(z) == 2; }

	static void lamp(TownKit k, int x, int z) {
		k.put(x, 0, z, "polished_andesite").put(x, 1, z, "stone_brick_wall").fill(x, 2, z, x, 3, z, "dark_oak_fence").put(x, 4, z, "dark_oak_slab[type=bottom]");
		k.put(x + 1, 3, z, "dark_oak_fence").put(x - 1, 3, z, "dark_oak_fence").put(x + 1, 2, z, "lantern[hanging=true]").put(x - 1, 2, z, "lantern[hanging=true]");
	}

	/** Two posts beside a street that runs from west to east, a chain over it and lanterns on the chain. */
	static void lights(TownKit k, int x, int half) {
		for (int s : new int[] { -1, 1 }) k.put(x, 0, s * half, "polished_andesite").fill(x, 1, s * half, x, 5, s * half, "spruce_fence").put(x, 6, s * half, "spruce_slab");
		k.fill(x, 5, -half + 1, x, 5, half - 1, "iron_chain[axis=z]");
		for (int z = -half + 1; z <= half - 1; z++) if ((z + half) % 2 == 1) k.put(x, 4, z, "lantern[hanging=true]");
	}

	/** The notice board: a low roof over a wooden wall of 7 blocks. What hangs on it comes later. */
	static void board(TownKit k) {
		k.fill(-3, 0, 0, 3, 0, 0, "stone_bricks|cobblestone|andesite").fill(-3, 1, 0, 3, 3, 0, "stripped_oak_log[axis=x]|oak_planks|oak_planks|stripped_oak_log[axis=x]");
		k.fill(-4, 0, 0, -4, 4, 0, "dark_oak_log").fill(4, 0, 0, 4, 4, 0, "dark_oak_log").fill(-3, 4, 0, 3, 4, 0, "stripped_dark_oak_log[axis=x]");
		k.fill(-5, 5, 0, 5, 5, 0, "dark_oak_slab").fill(-5, 4, 1, 5, 4, 1, "dark_oak_stairs[facing=north]").fill(-5, 4, -1, 5, 4, -1, "dark_oak_stairs[facing=south]");
		k.put(-4, 3, 1, "lantern[hanging=true]").put(4, 3, 1, "lantern[hanging=true]");
		k.put(-5, 0, 0, "barrel[facing=up]").put(-5, 1, 0, "potted_red_tulip").put(-4, 0, 1, "potted_fern").put(6, 0, -1, "hay_block").put(7, 0, -1, "hay_block").put(6, 1, -1, "hay_block[axis=x]");
	}

	static void bench(TownKit k, int x, int z, String looks) {
		boolean ns = looks.equals("north") || looks.equals("south");
		String back = switch (looks) { case "north" -> "south"; case "south" -> "north"; case "east" -> "west"; default -> "east"; };
		for (int i = 0; i < 3; i++) k.put(ns ? x + i : x, 0, ns ? z : z + i, "spruce_stairs[facing=" + back + "]");
	}

	/** A bed of flowers with a wooden edge. */
	static void flowers(TownKit k, int x0, int z0, int x1, int z1, String what) {
		for (int x = x0 + 1; x < x1; x++) for (int z = z0 + 1; z < z1; z++) k.put(x, 0, z, "grass_block").put(x, 1, z, what);
		for (int x = x0 + 1; x < x1; x++) k.put(x, 0, z0, "spruce_trapdoor[facing=north,open=true]").put(x, 0, z1, "spruce_trapdoor[facing=south,open=true]");
		for (int z = z0 + 1; z < z1; z++) k.put(x0, 0, z, "spruce_trapdoor[facing=west,open=true]").put(x1, 0, z, "spruce_trapdoor[facing=east,open=true]");
	}

	/** A small boat with a sail; its zero is the first block above the water. */
	static void sailboat(TownKit k, String sail) {
		k.fill(-1, -1, -3, 1, -1, 3, "spruce_planks").put(0, -1, 4, "spruce_planks").put(0, 0, 4, "dark_oak_slab").put(0, 0, -3, "dark_oak_planks");
		k.fill(-1, 0, -3, -1, 0, 3, "dark_oak_slab").fill(1, 0, -3, 1, 0, 3, "dark_oak_slab").fill(0, 0, 0, 0, 7, 0, "stripped_spruce_log").put(0, 8, 0, "spruce_fence").put(0, 1, -3, "lantern");
		for (int y = 2; y <= 7; y++) for (int z = 1; z <= 6 - (y - 2); z++) if (z <= 4) k.put(0, y, -z, sail);
		for (int y = 2; y <= 5; y++) for (int z = 1; z <= 5 - y; z++) k.put(0, y, z, sail);
	}

	/** A pier from its zero towards the south, so many blocks long. */
	static void pier(TownKit k, int length, int water) {
		for (int z = 0; z < length; z++) {
			k.fill(-1, 0, z, 1, 0, z, "spruce_slab[type=bottom]|spruce_slab[type=bottom]|oak_slab[type=bottom]");
			if (z % 4 == 1) for (int s : new int[] { -1, 1 }) { k.fill(s * 2, water - 4, z, s * 2, 1, z, "spruce_log"); if (z % 8 == 1) k.put(s * 2, 2, z, "lantern"); else k.put(s * 2, 2, z, "spruce_slab"); }
		}
		k.fill(-2, 0, length, 2, 0, length + 2, "spruce_slab[type=bottom]");
		k.posts(-3, water - 4, length - 1, 3, 1, length + 3, "spruce_log").posts(-3, 2, length - 1, 3, 2, length + 3, "lantern");
		k.put(2, 1, length + 2, "barrel[facing=up]").put(-2, 1, length + 2, "barrel[facing=up]");
	}
}
