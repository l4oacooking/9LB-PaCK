package dev.season.test.show;

import dev.season.Season;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;

/** Where the town lies and what stands where. x to the east, z to the south, zero is the fountain. */
final class TownPlan {
	private TownPlan() {}

	// ---- the place ----

	record Spot(BlockPos at, double score, String why) {}

	/** Looks for flat land with water in the west and hills behind it. Only calculates, builds no chunk for it. */
	static List<Spot> scout(ServerLevel l, int reach) {
		var gen = l.getChunkSource().getGenerator();
		var random = l.getChunkSource().randomState();
		Map<Long, Integer> known = new HashMap<>();
		java.util.function.IntBinaryOperator h = (x, z) -> known.computeIfAbsent(((long) (x >> 4) << 32) ^ (z >> 4 & 0xffffffffL), k -> gen.getBaseHeight((x >> 4 << 4) + 8, (z >> 4 << 4) + 8, Heightmap.Types.WORLD_SURFACE_WG, l, random));
		List<Spot> all = new ArrayList<>();
		for (int x = -reach; x <= reach; x += 32) for (int z = -reach; z <= reach; z += 32) {
			int h0 = h.applyAsInt(x, z);
			if (h0 < 64 || h0 > 74) continue;
			double uneven = 0;
			int n = 0;
			for (int dx = -32; dx <= 32; dx += 16) for (int dz = -32; dz <= 16; dz += 16) { int y = h.applyAsInt(x + dx, z + dz); uneven += Math.min(12, Math.abs(y - h0)) + (y <= 63 && dx > -32 ? 2 : 0); n++; }
			uneven /= n;
			if (uneven > 4) continue;
			double water = 0;
			for (int dx = -48; dx >= -96; dx -= 16) for (int dz = -48; dz <= 16; dz += 16) if (h.applyAsInt(x + dx, z + dz) <= 63) water += 1 / 20.0;
			if (water < .3) continue;
			double hills = 0;
			for (int a : new int[] { 0, 15, 30, 45, 65 }) {
				double best = 0;
				for (int d = 112; d <= 224; d += 16) best = Math.max(best, (h.applyAsInt(x - (int) (Math.cos(Math.toRadians(a)) * d), z - (int) (Math.sin(Math.toRadians(a)) * d)) - h0) / (double) d);
				hills += Math.min(.3, best);
			}
			String b = gen.getBiomeSource().getNoiseBiome(x >> 2, h0 >> 2, z >> 2, random.sampler()).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
			double nice = switch (b) { case "cherry_grove" -> .6; case "meadow", "flower_forest" -> .5; case "plains", "sunflower_plains" -> .35; case "forest", "birch_forest", "old_growth_birch_forest" -> .3; case "taiga", "windswept_forest" -> .15; default -> -1; };
			all.add(new Spot(new BlockPos(x, Math.clamp(h0, 65, 70), z), water * 1.5 + hills * 2.5 + nice - uneven * .25, "%s uneven %.1f water %.2f hills %.2f".formatted(b, uneven, water, hills)));
		}
		all.sort(java.util.Comparator.comparingDouble((Spot s) -> -s.score));
		List<Spot> best = new ArrayList<>();
		for (Spot s : all) if (best.size() < 8 && best.stream().allMatch(o -> o.at.distSqr(s.at) > 160 * 160)) best.add(s);
		return best;
	}

	// ---- the town ----

	static final int BANK_X = -6, BANK_Z = -16, BOARD_X = 8, BOARD_Z = -11;

	static void build(TownKit k) {
		k.land(-26, -31, 39, 23, 14);
		k.lake(-76, 14, 44, 48);
		ground(k);
		TownWorks.bank(k.at(BANK_X, 0, BANK_Z));
		TownWorks.tower(k.at(-21, 0, -10));
		TownWorks.fountain(k);
		TownWorks.house(k.at(-17, 0, -2, TownWorks.EAST), TownWorks.RED, 3, 8, true, true);
		TownWorks.house(k.at(-7, 0, 17, TownWorks.NORTH), TownWorks.SLATE, 4, 7, false, true);
		TownWorks.house(k.at(10, 0, 17, TownWorks.NORTH), TownWorks.PINK, 3, 7, true, false);
		TownWorks.house(k.at(13, 0, -17), TownWorks.WARM, 4, 8, true, true);
		TownWorks.house(k.at(24, 0, -9), TownWorks.PINK, 4, 8, false, true);
		TownWorks.house(k.at(34, 0, -9), TownWorks.RED, 3, 8, true, false);
		TownWorks.house(k.at(22, 0, 9, TownWorks.NORTH), TownWorks.SLATE, 3, 8, true, true);
		TownWorks.house(k.at(32, 0, 9, TownWorks.NORTH), TownWorks.WARM, 4, 8, true, true);
		TownWorks.board(k.at(BOARD_X, 0, BOARD_Z));
		for (int x : new int[] { 16, 23 }) TownWorks.lights(k, x, 5);
		for (int[] p : new int[][] { { -13, -9 }, { -14, 8 } }) TownWorks.lamp(k, p[0], p[1]);
		TownWorks.bench(k, -1, 7, "north");
		TownWorks.bench(k, -15, 9, "west");
		TownWorks.bench(k, 6, -1, "west");
		TownWorks.flowers(k, -11, -9, -7, -6, "pink_tulip|white_tulip|allium|azure_bluet");
		TownWorks.flowers(k, 2, 8, 6, 11, "red_tulip|orange_tulip|dandelion|oxeye_daisy");
		TownWorks.flowers(k, -12, 6, -7, 9, "cornflower|blue_orchid|azure_bluet|white_tulip");
		clutter(k);
		pier(k);
		k.joined();
	}

	private static void ground(TownKit k) {
		// The square with rounded corners, a rim, and a ring around the fountain.
		for (int x = -14; x <= 13; x++) for (int z = -10; z <= 11; z++) {
			double dx = Math.max(Math.abs(x + .5) - 9, 0), dz = Math.max(Math.abs(z - .5) - 6, 0), far = Math.hypot(dx, dz), d = Math.hypot(x, z);
			if (far > 5.4) continue;
			k.put(x, -1, z, far > 4.4 ? "polished_andesite|andesite|stone_bricks" : d >= 6.5 && d < 7.5 ? "polished_andesite" : d < 6.5 ? "stone_bricks|stone_bricks|chiseled_stone_bricks|cracked_stone_bricks" : (x + 100) % 6 == 0 || (z + 100) % 6 == 0 ? "polished_andesite|polished_andesite|andesite" : TownWorks.PAVING);
		}
		// The market street, the way to the lake, one to the hills and one to the south.
		for (int x = 10; x <= 44; x++) for (int z = -3; z <= 3; z++) k.put(x, -1, z, Math.abs(z) == 3 ? "stone_bricks|andesite|cobblestone|mossy_cobblestone|gravel" : "cobblestone|stone_bricks|andesite|gravel|cobblestone|polished_andesite|stone_bricks");
		for (int x = -30; x <= -13; x++) for (int z = 3; z <= 6; z++) k.put(x, -1, z, z == 3 || z == 6 ? "cobblestone|dirt_path|gravel|_" : TownWorks.ROAD);
		for (int z = -36; z <= -9; z++) for (int x = 5; x <= 7; x++) if (z < -11) k.put(x, -1, z, TownWorks.ROAD);
		for (int z = 10; z <= 30; z++) for (int x = 0; x <= 2; x++) k.put(x, -1, z, TownWorks.ROAD);
	}

	private static void clutter(TownKit k) {
		// Behind the stalls of the street.
		String[] things = { "barrel[facing=up]", "hay_block", "spruce_log[axis=x]", "composter[level=8]", "barrel[facing=south]", "pumpkin", "melon", "crafting_table" };
		int[] north = { 15, 18, 19, 22, 24, 26, 30, 31 }, south = { 15, 19, 20, 21, 24, 25, 28, 30, 33 };
		for (int i = 0; i < north.length; i++) { k.put(north[i], 0, -5, things[i]); if (i % 3 == 0) k.put(north[i], 1, -5, i % 2 == 0 ? "potted_fern" : "barrel[facing=up]"); }
		for (int i = 0; i < south.length; i++) { k.put(south[i], 0, 5, things[(i + 3) % 8]); if (i % 3 == 1) k.put(south[i], 1, 5, i % 2 == 0 ? "lantern" : "potted_dandelion"); }
		// Banners along the bank and the board, and a woodpile, a well for the cattle and some gardens.
		for (int s : new int[] { -1, 1 }) k.put(BANK_X + s * 5, 5, BANK_Z + 5, "yellow_wall_banner[facing=south]").put(BANK_X + s * 2, 5, BANK_Z + 5, "yellow_wall_banner[facing=south]");
		k.fill(-26, 0, -7, -25, 0, -5, "spruce_log[axis=x]").fill(-26, 1, -6, -25, 1, -6, "spruce_log[axis=x]");
		// A low wall towards the lake.
		k.fill(-17, 0, 7, -17, 0, 15, "stone_brick_wall");
		for (int z = 7; z <= 15; z += 4) k.put(-17, 0, z, "polished_andesite").put(-17, 1, z, "lantern");
		k.put(-15, 0, 2, "hay_block").put(-14, 0, 2, "barrel[facing=up]").put(-15, 1, 2, "potted_cornflower");
		k.put(4, 0, 14, "hay_block").put(5, 0, 14, "hay_block").put(4, 1, 14, "hay_block[axis=x]").put(5, 0, 15, "barrel[facing=up]");
		for (int z = 20; z <= 23; z++) for (int x = 6; x <= 14; x++) k.put(x, -1, z, x == 10 ? "water" : "farmland[moisture=7]").put(x, 0, z, x == 10 ? "_" : "wheat[age=7]|wheat[age=7]|wheat[age=6]|carrots[age=7]");
		// Hedges with gates of leaves.
		for (int x = -15; x <= -4; x++) if (x != -9) k.put(x, 0, -31, "azalea_leaves[persistent=true]|flowering_azalea_leaves[persistent=true]|oak_leaves[persistent=true]");
		for (int z = -29; z <= -13; z++) k.put(4, 0, z, "azalea_leaves[persistent=true]|flowering_azalea_leaves[persistent=true]|oak_leaves[persistent=true]");
		for (int z = -28; z <= -14; z += 7) k.put(-16, 0, z, "azalea_leaves[persistent=true]").put(-16, 1, z, "flowering_azalea_leaves[persistent=true]");
	}

	/** Down to the lake, wherever it begins. */
	private static void pier(TownKit k) {
		int sea = k.l.getSeaLevel(), edge = -30;
		while (edge > -90 && TownKit.ground(k.l, k.o.getX() + edge, k.o.getZ() + 5) >= sea) edge--;
		Season.LOG.info("SCENE NOTE the lake begins at {}", edge);
		if (edge <= -90) return;
		for (int x = -31; x > edge; x--) for (int z = 4; z <= 5; z++) { int y = TownKit.ground(k.l, k.o.getX() + x, k.o.getZ() + z) - k.o.getY(); k.fill(x, y, z, x, y + 3, z, "air").put(x, y - 1, z, TownWorks.ROAD); }
		int w = sea - k.o.getY();
		TownWorks.pier(k.at(edge + 2, w, 5, TownWorks.WEST), 14, -1);
		shore = edge;
		TownWorks.sailboat(k.at(-54, w, -9, TownWorks.WEST), "white_wool");
		TownWorks.sailboat(k.at(-70, w, 14, Rotation.NONE), "red_wool|white_wool");
	}
	static int shore = -45;

	/** Trees, for the command that grows them: kind, x, z. */
	static final Object[][] TREES = { { "cherry", -19, -22 }, { "fancy_oak", 5, 24 }, { "cherry", 4, 13 }, { "fancy_oak", 20, -24 }, { "cherry", 28, -24 }, { "oak", 39, -14 }, { "birch", 40, 8 }, { "birch", -26, -18 }, { "oak", 12, -30 }, { "fancy_oak", -14, 26 }, { "spruce", 42, -4 }, { "cherry", -18, 20 } };
}
