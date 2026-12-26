package dev.season.test.show;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The jumping track over the cliff in front of the cherry grove. */
final class SpeedJump {
	/** Where one jumps to: x, height of the feet, z, half the width. The last one is the finish. */
	static final double[][] PADS = { { 679, 112, 158, 1 }, { 674, 112.5, 160, 1 }, { 669, 113, 161, 1 }, { 663, 113, 161, 2 }, { 657, 113.5, 160, 1 }, { 652, 114, 158, 1 }, { 647, 114.5, 157, 1 }, { 642, 115, 155, 1 }, { 636, 115, 153, 2 }, { 635, 115, 147, 1 }, { 636, 115, 139, 3 } };
	static final BlockPos START = new BlockPos(687, 112, 157), ONE = new BlockPos(663, 113, 161), TWO = new BlockPos(636, 115, 153), FINISH = new BlockPos(636, 115, 139), BOARD = new BlockPos(635, 116, 136), MIDDLE = new BlockPos(660, 113, 155);

	private SpeedJump() {}

	static Vec3 pad(int i) { return new Vec3(PADS[i][0] + .5, PADS[i][1], PADS[i][2] + .5); }

	private static void set(ServerLevel l, int x, int y, int z, BlockState s) { l.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
	private static void set(ServerLevel l, int x, int y, int z, Block b) { set(l, x, y, z, b.defaultBlockState()); }
	private static BlockState beam(boolean alongX) { return Blocks.CHERRY_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z); }
	private static BlockState lamp(boolean hangs) { return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hangs); }
	private static final BlockState LEAF = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

	static void build(ServerLevel l) {
		Random r = new Random(3);
		deck(l, 683, 693, 153, 161, 111);
		for (int z = 153; z <= 161; z += 8) for (int x = 684; x <= 693; x++) rail(l, x, 112, z, x % 3 == 0);
		for (int z = 154; z <= 160; z++) if (Math.abs(z - 157) > 1) rail(l, 693, 112, z, false);
		for (int z = 156; z <= 158; z++) for (int k = 0; k < 3; k++) if (l.getBlockState(new BlockPos(694 + k, 111 - k, z)).isAir() || k == 0) set(l, 694 + k, 111 - k, z, Blocks.CHERRY_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
		arch(l, 684, 112, 157, 4, false, Blocks.BLACK_CONCRETE, Blocks.WHITE_CONCRETE);
		for (int i = 0; i < PADS.length - 1; i++) {
			int x = (int) PADS[i][0], z = (int) PADS[i][2], feet = (int) Math.floor(PADS[i][1]);
			if (PADS[i][3] == 2) tower(l, x, feet, z, i == 3); else if (PADS[i][1] > feet) wood(l, x, feet, z); else island(l, r, x, feet, z, i == 9);
		}
		deck(l, 632, 640, 136, 143, 114);
		for (int x : new int[] { 632, 640 }) for (int z = 137; z <= 142; z++) rail(l, x, 115, z, z % 3 == 1);
		for (int x = 633; x <= 639; x++) if (x < 635 || x > 636) rail(l, x, 115, 136, false);
		arch(l, 636, 115, 142, 3, true, Blocks.BLACK_CONCRETE, Blocks.WHITE_CONCRETE);
		// Behind the board stands one of the trees; flowers and a cake for whoever is there first.
		for (int x : new int[] { 635, 636 }) for (int h = 115; h < 119; h++) set(l, x, h, 135, h == 118 ? beam(true) : Blocks.CHERRY_PLANKS.defaultBlockState());
		set(l, 633, 115, 137, Blocks.BARREL); set(l, 633, 116, 137, Blocks.CAKE); set(l, 639, 115, 137, Blocks.BARREL); set(l, 639, 116, 137, Blocks.POTTED_PINK_TULIP);
	}

	private static boolean firm(BlockState s) { return s.isSolidRender() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES); }
	private static void leg(ServerLevel l, int x, int y, int z, Block log) { for (int h = y; h > l.getMinY() && !firm(l.getBlockState(new BlockPos(x, h, z))); h--) set(l, x, h, z, h % 7 == 0 ? Blocks.CHERRY_LOG : log); }

	/** Planks in a frame of logs, on legs down to the ground, free air above. */
	private static void deck(ServerLevel l, int x0, int x1, int z0, int z1, int y) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			for (int h = y + 1; h < y + 14; h++) set(l, x, h, z, Blocks.AIR);
			boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
			set(l, x, y, z, ex || ez ? beam(ez && !ex) : Blocks.CHERRY_PLANKS.defaultBlockState());
			if ((ex || x == (x0 + x1) / 2) && ez) leg(l, x, y - 1, z, Blocks.STRIPPED_CHERRY_LOG);
			else if ((ex || ez) && l.getBlockState(new BlockPos(x, y - 1, z)).isAir()) set(l, x, y - 1, z, Blocks.CHERRY_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP).setValue(TrapDoorBlock.FACING, ez ? z == z0 ? Direction.SOUTH : Direction.NORTH : x == x0 ? Direction.EAST : Direction.WEST));
		}
	}
	private static void rail(ServerLevel l, int x, int y, int z, boolean light) { SpeedIce.join(l, new BlockPos(x, y, z), Blocks.CHERRY_FENCE.defaultBlockState()); if (light) set(l, x, y + 1, z, lamp(false)); }

	/** Two posts and a chequered beam over the way. */
	private static void arch(ServerLevel l, int x, int y, int z, int half, boolean alongX, Block a, Block b) {
		for (int i = -half; i <= half; i++) {
			int px = alongX ? x + i : x, pz = alongX ? z : z + i;
			boolean post = Math.abs(i) == half;
			if (post) { for (int h = 0; h < 7; h++) set(l, px, y + h, pz, h == 0 || h > 4 ? Blocks.CHERRY_LOG : Blocks.STRIPPED_CHERRY_LOG); set(l, px, y + 7, pz, lamp(false)); continue; }
			for (int h = 5; h < 7; h++) set(l, px, y + h, pz, (i + h & 1) == 0 ? a : b);
			if (Math.abs(i) == half - 1) set(l, px, y + 4, pz, lamp(true));
			if (Math.abs(i) % 2 == 0) set(l, px, y + 7, pz, LEAF);
		}
	}

	/** A checkpoint on four long legs. */
	private static void tower(ServerLevel l, int x, int feet, int z, boolean first) {
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
			boolean ex = Math.abs(dx) == 2, ez = Math.abs(dz) == 2;
			for (int h = 0; h < 10; h++) set(l, x + dx, feet + h, z + dz, Blocks.AIR);
			set(l, x + dx, feet - 1, z + dz, ex && ez ? Blocks.CHERRY_LOG.defaultBlockState() : ex || ez ? beam(ez) : Blocks.CHERRY_PLANKS.defaultBlockState());
			if (ex && ez) leg(l, x + dx, feet - 2, z + dz, Blocks.STRIPPED_CHERRY_LOG);
		}
		// Beams between the legs, and struts below the floor.
		for (int h = feet - 8; h > feet - 45; h -= 7) for (int i = -1; i <= 1; i++) for (int s : new int[] { -2, 2 }) {
			if (l.getBlockState(new BlockPos(x + i, h, z + s)).isAir()) set(l, x + i, h, z + s, Blocks.STRIPPED_CHERRY_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
			if (l.getBlockState(new BlockPos(x + s, h, z + i)).isAir()) set(l, x + s, h, z + i, Blocks.STRIPPED_CHERRY_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
		}
		for (int s : new int[] { -2, 2 }) for (int i = -1; i <= 1; i++) {
			set(l, x + i, feet - 2, z + s, i == 0 ? lamp(true) : Blocks.CHERRY_STAIRS.defaultBlockState().setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP).setValue(StairBlock.FACING, i < 0 ? Direction.WEST : Direction.EAST));
			if (first) rail(l, x + i, feet, z + s, false);
		}
		if (first) arch5(l, x, feet, z); else { for (int i = -1; i <= 1; i++) rail(l, x - 2, feet, z + i, i == 0); for (int c : new int[] { -2, 2 }) { set(l, x - 2, feet, z + c, Blocks.CHERRY_LOG); set(l, x - 2, feet + 1, z + c, LEAF); } }
	}
	private static void arch5(ServerLevel l, int x, int y, int z) {
		for (int i = -2; i <= 2; i++) {
			if (Math.abs(i) == 2) { for (int h = 0; h < 5; h++) if (h < 4) SpeedIce.join(l, new BlockPos(x, y + h, z + i), Blocks.CHERRY_FENCE.defaultBlockState()); else set(l, x, y + h, z + i, Blocks.CHERRY_PLANKS); set(l, x, y + 5, z + i, lamp(false)); continue; }
			set(l, x, y + 4, z + i, i == 0 ? Blocks.PINK_WOOL : Blocks.MAGENTA_WOOL);
			set(l, x, y + 5, z + i, LEAF);
			if (i == 0) set(l, x, y + 3, z, lamp(true));
		}
	}

	/** A small piece of land in the air, with roots below. */
	private static void island(ServerLevel l, Random r, int x, int feet, int z, boolean alongZ) {
		Block[] stone = { Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.TUFF };
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			int far = Math.abs(dx) + Math.abs(dz), deep = far == 0 ? 6 : far == 1 ? 3 + r.nextInt(2) : 2 + r.nextInt(2);
			set(l, x + dx, feet - 1, z + dz, Blocks.GRASS_BLOCK);
			for (int h = 2; h <= deep; h++) set(l, x + dx, feet - h, z + dz, h == 2 ? Blocks.DIRT : h == 3 && r.nextBoolean() ? Blocks.ROOTED_DIRT : stone[r.nextInt(4)]);
			if (far == 2 && r.nextInt(3) > 0) set(l, x + dx, feet, z + dz, Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FLOWER_AMOUNT, 2 + r.nextInt(3)));
			if (far == 1) set(l, x + dx, feet - deep - 1, z + dz, r.nextBoolean() ? Blocks.HANGING_ROOTS.defaultBlockState() : Blocks.AIR.defaultBlockState());
		}
		set(l, x, feet - 7, z, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
		// Leaves grow over the sides that nobody jumps over.
		for (int s : new int[] { -2, 2 }) for (int h = 1; h < 4; h++) { int i = h == 1 ? r.nextInt(3) - 1 : 0; if (h < 3 || r.nextBoolean()) set(l, x + (alongZ ? s : i), feet - h, z + (alongZ ? i : s), LEAF); }
	}

	/** A wooden step with a lantern below. */
	private static void wood(ServerLevel l, int x, int feet, int z) {
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			set(l, x + dx, feet, z + dz, Blocks.CHERRY_SLAB);
			if (dx == 0 || dz == 0) set(l, x + dx, feet - 1, z + dz, dx == 0 && dz == 0 ? Blocks.CHERRY_LOG.defaultBlockState() : Blocks.STRIPPED_CHERRY_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, dz == 0 ? Direction.Axis.X : Direction.Axis.Z));
		}
		for (int h = 2; h < 6; h++) set(l, x, feet - h, z, h < 4 ? Blocks.CHERRY_LOG : Blocks.CHERRY_FENCE);
		for (int[] s : new int[][] { { -1, 0 }, { 1, 0 } }) set(l, x + s[0], feet - 2, z, lamp(true));
		set(l, x, feet - 6, z, lamp(true));
	}
}
