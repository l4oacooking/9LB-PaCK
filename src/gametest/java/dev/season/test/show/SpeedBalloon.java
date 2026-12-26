package dev.season.test.show;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What the players of the build battle build: hot-air balloons, each with another idea. */
final class SpeedBalloon {
	static final int RAINBOW = 0, CIRCUS = 1, CREEPER = 2, HEART = 3, CUBE = 4, NIGHT = 5, DUCK = 6;
	/** From the lawn to the mouth, and from there to the top. */
	static final int MOUTH = 10, TALL = 15;

	private final Map<BlockPos, BlockState> all = new LinkedHashMap<>();
	private final BlockPos m;
	private final Random r;

	private SpeedBalloon(BlockPos m, int style) { this.m = m; r = new Random(77 + style); }

	/** @param lawn the middle block of the lawn @param to how much of it is there already, in blocks above the lawn */
	static void build(ServerLevel l, BlockPos lawn, int style, int to) {
		SpeedBalloon b = new SpeedBalloon(lawn, style);
		b.garden(style);
		b.basket(style);
		b.skin(style);
		b.all.forEach((pos, s) -> { if (pos.getY() - lawn.getY() <= to) l.setBlock(pos, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); });
		b.all.forEach((pos, s) -> { if (pos.getY() - lawn.getY() <= to && s.is(net.minecraft.tags.BlockTags.FENCES)) l.setBlock(pos, Block.updateFromNeighbourShapes(l.getBlockState(pos), l, pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); });
	}

	private void put(int x, int y, int z, BlockState s) { all.put(m.offset(x, y, z), s); }
	private void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }

	private static double radius(double y) {
		double wide = 6.4, mid = 8.6;
		return y >= mid ? Math.sqrt(Math.max(0, wide * wide - (y - mid) * (y - mid))) : 1.9 + (wide - 1.9) * Math.pow(Math.sin(y / mid * Math.PI / 2), 1.1);
	}

	private void skin(int style) {
		if (style == CUBE) { cube(); return; }
		for (int y = 0; y <= TALL; y++) for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
			double far = Math.hypot(x, z), rad = radius(y);
			if (far > rad + .35) continue;
			// Hollow, but without holes where it bends in.
			boolean shell = far > rad - .85 || y == TALL || y > 8 && far > radius(y + 1) - .4;
			if (shell && !(y == 0 && far < 1.6)) put(x, MOUTH + y, z, color(style, x, y, z));
		}
		if (style == DUCK) for (int x = -2; x <= 2; x++) { for (int z = 6; z <= 8; z++) if (Math.abs(x) < 2 || z < 8) put(x, MOUTH + 7, z, Blocks.ORANGE_CONCRETE); if (Math.abs(x) < 2) put(x, MOUTH + 8, 7, Blocks.ORANGE_WOOL); }
		if (style == CIRCUS) for (int a = 0; a < 16; a++) put((int) Math.round(Math.cos(a * Math.PI / 8) * 7.2), MOUTH + 8, (int) Math.round(Math.sin(a * Math.PI / 8) * 7.2), Blocks.GOLD_BLOCK);
	}

	private BlockState color(int style, int x, int y, int z) {
		double a = Math.atan2(z, x) + Math.PI;
		int u = Math.abs(x), v = y - 8;
		boolean front = z > 0;
		return (switch (style) {
			case RAINBOW -> new Block[] { Blocks.PURPLE_WOOL, Blocks.PURPLE_WOOL, Blocks.BLUE_WOOL, Blocks.BLUE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIME_WOOL, Blocks.LIME_WOOL, Blocks.YELLOW_WOOL, Blocks.YELLOW_WOOL, Blocks.ORANGE_WOOL, Blocks.ORANGE_WOOL, Blocks.RED_WOOL, Blocks.RED_WOOL, Blocks.RED_WOOL, Blocks.RED_WOOL }[y];
			case CIRCUS -> (int) Math.floor((a + Math.PI / 16) / (Math.PI / 8)) % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL;
			case CREEPER -> front && (v >= 1 && v <= 2 && (u == 2 || u == 3) || (v == 0 || v == -1) && u <= 1 || (v == -2 || v == -1) && u <= 2 && u >= 1 || v == -3 && u == 2) ? Blocks.BLACK_CONCRETE : r.nextInt(5) == 0 ? Blocks.GREEN_CONCRETE : r.nextInt(3) == 0 ? Blocks.LIME_CONCRETE : Blocks.LIME_WOOL;
			case HEART -> front && (v == 3 && (u == 1 || u == 2) || (v == 2 || v == 1) && u <= 3 || v == 0 && u <= 2 || v == -1 && u <= 1 || v == -2 && u == 0) ? Blocks.RED_CONCRETE : y % 5 == 0 ? Blocks.WHITE_WOOL : Blocks.PINK_WOOL;
			case NIGHT -> r.nextInt(13) == 0 ? Blocks.SEA_LANTERN : y > 11 ? Blocks.BLACK_CONCRETE : y > 6 ? Blocks.BLUE_CONCRETE : y > 2 ? Blocks.PURPLE_CONCRETE : Blocks.MAGENTA_CONCRETE;
			default -> front && (v == 2 || v == 3) && (u == 3 || u == 2) ? Blocks.BLACK_CONCRETE : Blocks.YELLOW_WOOL;
		}).defaultBlockState();
	}

	/** Somebody had a simpler idea of a balloon. */
	private void cube() {
		for (int x = -5; x <= 5; x++) for (int y = 0; y <= 10; y++) for (int z = -5; z <= 5; z++) {
			if (Math.abs(x) < 5 && y > 0 && y < 10 && Math.abs(z) < 5) continue;
			int u = Math.abs(x), v = y - 5;
			boolean face = z == 5 && (u == 2 && (v == 1 || v == 2) || v == -3 && u <= 2 || v == -2 && u == 3);
			put(x, MOUTH + y, z, face ? Blocks.BLACK_WOOL : r.nextInt(16) == 0 ? Blocks.HAY_BLOCK : Blocks.YELLOW_WOOL);
		}
	}

	private void basket(int style) {
		boolean dark = style == NIGHT || style == CIRCUS;
		Block floor = dark ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS, wall = style == CUBE ? Blocks.COBBLESTONE : dark ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.STRIPPED_SPRUCE_WOOD, fence = dark ? Blocks.DARK_OAK_FENCE : Blocks.SPRUCE_FENCE;
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2, corner = Math.abs(x) == 2 && Math.abs(z) == 2;
			put(x, 3, z, corner ? wall : floor);
			if (!edge) continue;
			put(x, 4, z, corner ? Blocks.DARK_OAK_LOG.defaultBlockState() : wall.defaultBlockState());
			put(x, 5, z, fence);
			if (corner) for (int y = 6; y < MOUTH + (style == CUBE ? 0 : 1); y++) put(x, y, z, fence);
		}
		put(0, 5, 2, Blocks.AIR); put(0, 4, 2, Blocks.AIR);
		for (int y = 1; y <= 3; y++) put(0, y, 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
		for (int y = 1; y <= 2; y++) put(0, y, 2, wall);
		put(0, MOUTH - 1, 0, Blocks.SHROOMLIGHT);
		put(0, MOUTH - 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		for (int x : new int[] { -2, 2 }) for (int z : new int[] { -2, 2 }) for (int y = 1; y <= 2; y++) put(x, y, z, Blocks.IRON_CHAIN);
		put(-1, 4, -1, Blocks.BARREL);
		put(1, 4, -1, Blocks.HAY_BLOCK);
	}

	private void garden(int style) {
		for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) < 4 || style == CUBE && r.nextInt(3) > 0) continue;
			int n = r.nextInt(style == HEART ? 9 : 14);
			Block b = n < 4 ? Blocks.SHORT_GRASS : n == 4 ? style == NIGHT ? Blocks.ALLIUM : style == HEART ? Blocks.PINK_TULIP : Blocks.POPPY : n == 5 ? style == NIGHT ? Blocks.BLUE_ORCHID : style == HEART ? Blocks.PINK_PETALS : Blocks.OXEYE_DAISY : null;
			if (b != null) put(x, 1, z, b);
		}
		// The way to the ladder.
		for (int z = 3; z <= 10; z++) for (int x = -1; x <= 1; x++) { if (Math.abs(x) == 1 && r.nextInt(4) == 0) continue; put(x, 0, z, style == NIGHT ? r.nextBoolean() ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES : r.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH); put(x, 1, z, Blocks.AIR); }
		for (int x : new int[] { -2, 2 }) for (int z : new int[] { 5, 9 }) { put(x, 1, z, Blocks.SPRUCE_FENCE); put(x, 2, z, (style == NIGHT ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()); }
		switch (style) {
			case RAINBOW -> { tree(-7, -6, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES); stall(6, 6, Blocks.RED_WOOL, Blocks.WHITE_WOOL); }
			case CIRCUS -> { tree(7, -7, Blocks.OAK_LOG, Blocks.OAK_LEAVES); stall(-7, 5, Blocks.RED_WOOL, Blocks.YELLOW_WOOL); for (int i = -3; i <= 3; i++) if (i != 0) put(i * 3, 1, 10, Blocks.OAK_FENCE); }
			case CREEPER -> { tree(-7, 6, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES); for (int x = 5; x <= 8; x++) for (int z = 4; z <= 7; z++) put(x, 0, z, Blocks.WATER); put(6, 1, 5, Blocks.LILY_PAD); put(4, 1, 6, Blocks.SUGAR_CANE); put(4, 2, 6, Blocks.SUGAR_CANE); }
			case HEART -> { tree(-7, 5, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES); tree(7, -4, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES); }
			case CUBE -> { put(5, 1, 6, Blocks.CRAFTING_TABLE); put(6, 1, 6, Blocks.CHEST); put(-6, 1, 7, Blocks.DIRT); put(-6, 2, 7, Blocks.DIRT); put(-6, 3, 7, Blocks.TORCH); put(-5, 1, 7, Blocks.DIRT); }
			case NIGHT -> { tree(-7, -5, Blocks.PALE_OAK_LOG, Blocks.PALE_OAK_LEAVES); put(6, 1, 6, Blocks.AMETHYST_BLOCK); put(6, 2, 6, Blocks.AMETHYST_CLUSTER); put(7, 1, 6, Blocks.AMETHYST_CLUSTER); }
			default -> { for (int x = -8; x <= -4; x++) for (int z = 3; z <= 8; z++) if (Math.hypot(x + 6, z - 5.5) < 2.9) put(x, 0, z, Blocks.WATER); tree(7, 6, Blocks.OAK_LOG, Blocks.OAK_LEAVES); put(-6, 1, 5, Blocks.LILY_PAD); }
		}
		// Bales and crates beside the balloon, as if it had just been loaded.
		put(4, 1, 1, Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X)); put(4, 1, 0, Blocks.BARREL); put(4, 2, 1, Blocks.BARREL); put(-4, 1, -1, Blocks.HAY_BLOCK);
	}

	private void stall(int x, int z, Block a, Block b) {
		for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) put(x + dx, 4, z + dz, (dx & 1) == 0 ? a : b);
		for (int dx : new int[] { -2, 2 }) for (int y = 1; y <= 3; y++) put(x + dx, y, z + 1, Blocks.OAK_FENCE);
		for (int dx = -2; dx <= 2; dx++) put(x + dx, 1, z - 1, Blocks.SPRUCE_PLANKS);
		put(x, 2, z - 1, Blocks.CAKE);
	}

	private void tree(int x, int z, Block log, Block leaves) {
		BlockState leaf = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 3; y <= 6; y++) if (Math.abs(dx) + Math.abs(dz) + (y == 6 ? 2 : 0) <= 3 && !(Math.abs(dx) + Math.abs(dz) == 3 && r.nextInt(3) == 0)) put(x + dx, y, z + dz, leaf);
		for (int y = 1; y <= 4; y++) put(x, y, z, log);
	}
}
