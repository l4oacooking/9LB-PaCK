package dev.season.test.show;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;

/** The ice track between the ice spikes: the way itself, gates, a tunnel, a stand for the audience and a hut with the board. */
final class SpeedIce {
	static final int Y = 64;
	static final SpeedTrack T = new SpeedTrack(Y, new double[][] { { -744, 683 }, { -758, 681 }, { -768, 688 }, { -770, 702 }, { -766, 718 }, { -758, 734 }, { -757, 748 }, { -748, 762 }, { -734, 767 }, { -720, 762 }, { -715, 749 }, { -718, 735 }, { -721, 721 }, { -716, 708 }, { -718, 695 }, { -728, 685 } });
	/** Where the checkpoints are, along the way. */
	static final double[] POINTS = { 38, 98, 153, 212 };
	static final BlockPos MIDDLE = new BlockPos(-742, 64, 720), BOARD = new BlockPos(-746, 65, 673);

	private SpeedIce() {}

	private static void set(ServerLevel l, int x, int y, int z, BlockState s) { l.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
	private static void set(ServerLevel l, int x, int y, int z, Block b) { set(l, x, y, z, b.defaultBlockState()); }
	/** With its neighbours, for fences and panes that hold on to each other. */
	static void join(ServerLevel l, BlockPos p, BlockState s) { l.setBlock(p, Block.updateFromNeighbourShapes(s, l, p), 3); }

	static void build(ServerLevel l) {
		T.build(l);
		T.ribs(l, 157, 206);
		T.gate(l, 2, Blocks.DARK_OAK_LOG, Blocks.BLACK_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.GOLD_BLOCK, 6);
		Block[][] looks = { { Blocks.BLUE_WOOL, Blocks.LIGHT_BLUE_WOOL }, { Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL }, { Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL }, { Blocks.RED_WOOL, Blocks.WHITE_WOOL } };
		for (int i = 0; i < POINTS.length; i++) if (i != 2) T.gate(l, POINTS[i] + 1, Blocks.SPRUCE_LOG, looks[i][0], looks[i][1], Blocks.SPRUCE_PLANKS, 6);
		stand(l);
		hut(l);
		Block[] flags = { Blocks.RED_BANNER, Blocks.YELLOW_BANNER, Blocks.LIGHT_BLUE_BANNER, Blocks.ORANGE_BANNER, Blocks.LIME_BANNER, Blocks.MAGENTA_BANNER };
		// Bales on the outside of the bends, where somebody would fly off, and flags.
		for (double[] bend : new double[][] { { 18, 34 }, { 104, 142 }, { 208, 228 } }) {
			T.row(l, bend[0], bend[1], 1.02, SpeedTrack.HALF + 2.8, (p, n) -> { if (n % 7 < 5) { bale(l, p, n); if (n % 7 > 0 && n % 7 < 4) bale(l, p.above(), n + 1); } });
			T.row(l, bend[0] + 2, bend[1], 7.1, SpeedTrack.HALF + 4.6, (p, n) -> pole(l, p, flags[n % 6], 3, rotation(p)));
		}
		T.row(l, 44, 92, 9, SpeedTrack.HALF + 3.2, (p, n) -> lamp(l, p));
		T.row(l, 40, 92, 9, -SpeedTrack.HALF - 3.2, (p, n) -> lamp(l, p));
		T.row(l, 6, 16, 5, -SpeedTrack.HALF - 3.2, (p, n) -> pole(l, p, flags[n + 2], 3, rotation(p)));
		// The audience that never gets cold.
		T.row(l, 209, 230, 2.3, SpeedTrack.HALF + 6.4, (p, n) -> golem(l, p, n % 3 != 1));
		T.row(l, 108, 138, 5, SpeedTrack.HALF + 6, (p, n) -> golem(l, p, n % 2 == 0));
		for (int[] t : new int[][] { { -751, 667, 8 }, { -737, 668, 7 }, { -756, 671, 5 }, { -733, 672, 6 }, { -757, 694, 6 }, { -734, 697, 7 }, { -776, 690, 6 } }) tree(l, new BlockPos(t[0], l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, t[0], t[1]), t[1]), t[2]);
	}

	private static void bale(ServerLevel l, BlockPos p, int n) { l.setBlock(p, Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, n % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z), 2); }
	/** A flag looks at the way. */
	private static int rotation(BlockPos p) { var to = T.at(T.along(p.getX() + .5, p.getZ() + .5), 0); double yaw = Math.toDegrees(Math.atan2(-(to.x - p.getX() - .5), to.z - p.getZ() - .5)); return Math.floorMod((int) Math.round(yaw / 22.5), 16); }
	private static void pole(ServerLevel l, BlockPos p, Block banner, int high, int rotation) {
		for (int h = 0; h < high; h++) l.setBlock(p.above(h), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
		l.setBlock(p.above(high), banner.defaultBlockState().setValue(BannerBlock.ROTATION, rotation), 2);
	}
	private static void lamp(ServerLevel l, BlockPos p) {
		l.setBlock(p, Blocks.SPRUCE_LOG.defaultBlockState(), 2);
		l.setBlock(p.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
		l.setBlock(p.above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 2);
	}
	static void still(ServerLevel l, Entity e, double x, double y, double z, float yaw) {
		e.snapTo(x, y, z, yaw, 0);
		e.setYHeadRot(yaw);
		e.setYBodyRot(yaw);
		if (e instanceof Mob m) { m.setNoAi(true); m.setPersistenceRequired(); }
		e.setSilent(true);
		l.addFreshEntity(e);
	}
	private static void golem(ServerLevel l, BlockPos p, boolean pumpkin) {
		SnowGolem g = EntityType.SNOW_GOLEM.create(l, EntitySpawnReason.COMMAND);
		if (g == null) return;
		g.setPumpkin(pumpkin);
		var to = T.at(T.along(p.getX() + .5, p.getZ() + .5) - 3, 0);
		still(l, g, p.getX() + .5, p.getY(), p.getZ() + .5, (float) Math.toDegrees(Math.atan2(-(to.x - p.getX() - .5), to.z - p.getZ() - .5)));
	}
	/** A small spruce with snow on it. */
	private static void tree(ServerLevel l, BlockPos p, int high) {
		BlockState leaf = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (int h = 0; h < high; h++) l.setBlock(p.above(h), Blocks.SPRUCE_LOG.defaultBlockState(), 2);
		for (int h = 1; h <= high; h++) {
			int r = h == high ? 0 : (high - h) % 2 == 1 ? Math.min(3, (high - h) / 2 + 1) : Math.min(2, (high - h) / 2);
			for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if ((Math.abs(x) + Math.abs(z) > 0 || h == high) && Math.abs(x) + Math.abs(z) <= r + (r > 1 ? 1 : 0)) l.setBlock(p.offset(x, h, z), leaf, 2);
		}
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int h = high + 1; h > 0; h--) { BlockPos q = p.offset(x, h, z); if (l.getBlockState(q.below()).is(Blocks.SPRUCE_LEAVES)) { if (l.getBlockState(q).isAir()) l.setBlock(q, Blocks.SNOW.defaultBlockState(), 2); break; } }
	}

	/** South of the start: steps to sit on, below a striped roof. */
	private static void stand(ServerLevel l) {
		int x0 = -754, x1 = -738, z0 = 692;
		for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0; z <= z0 + 7; z++) {
			for (int y = 60; y < 64; y++) set(l, x, y, z, Blocks.SPRUCE_PLANKS);
			for (int y = 64; y < 78; y++) set(l, x, y, z, Blocks.AIR);
		}
		BlockState seat = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
		for (int x = x0; x <= x1; x++) for (int r = 0; r < 4; r++) {
			int z = z0 + 1 + r;
			for (int y = 64; y < 64 + r; y++) set(l, x, y, z, x == x0 || x == x1 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
			set(l, x, 64 + r, z, (x - x0) % 8 == 4 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : seat);
			if (r == 3) for (int y = 64; y < 68; y++) set(l, x, y, z + 1, Blocks.DARK_OAK_PLANKS);
		}
		Block[] flags = { Blocks.RED_WALL_BANNER, Blocks.WHITE_WALL_BANNER };
		for (int x = x0; x <= x1; x++) {
			boolean post = (x - x0) % 4 == 0;
			set(l, x, 64, z0, post ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_PLANKS);
			if (post) { join(l, new BlockPos(x, 65, z0), Blocks.SPRUCE_FENCE.defaultBlockState()); set(l, x, 66, z0, Blocks.LANTERN); } else join(l, new BlockPos(x, 65, z0), Blocks.SPRUCE_FENCE.defaultBlockState());
			if (post) for (int y = 64; y < 73; y++) set(l, x, y, z0 + 6, Blocks.STRIPPED_DARK_OAK_LOG);
			if (post) for (int y = 66; y < 74; y++) if (y > 66) set(l, x, y, z0, Blocks.DARK_OAK_FENCE);
			if (post) set(l, x, 66, z0, Blocks.DARK_OAK_FENCE);
			for (int z = z0 - 1; z <= z0 + 7; z++) { boolean red = Math.floorDiv(x - x0, 2) % 2 == 0; set(l, x, 74 - (z - z0 + 1) / 4, z, red ? Blocks.RED_WOOL : Blocks.WHITE_WOOL); }
			if (!post) set(l, x, 64, z0 - 1, flags[x & 1].defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
			if ((x - x0) % 4 == 2) set(l, x, 73, z0 + 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		int[][] seats = { { 1, 0 }, { 3, 1 }, { 5, 0 }, { 7, 2 }, { 9, 1 }, { 11, 0 }, { 13, 2 }, { 15, 1 }, { 2, 3 }, { 10, 3 } };
		for (int i = 0; i < seats.length; i++) {
			double x = x0 + seats[i][0] + .5, y = 64.5 + seats[i][1], z = z0 + 1.45 + seats[i][1];
			Entity e = i % 4 == 2 ? EntityType.VILLAGER.create(l, EntitySpawnReason.COMMAND) : EntityType.SNOW_GOLEM.create(l, EntitySpawnReason.COMMAND);
			if (e instanceof SnowGolem g) g.setPumpkin(i % 3 != 1);
			if (e != null) still(l, e, x, y, z, 180 + (i % 5 - 2) * 14);
		}
	}

	/** North of the start: the race office, with the board on its wall. */
	private static void hut(ServerLevel l) {
		int x0 = -749, x1 = -741, z0 = 666, z1 = 672, y = 64;
		for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 3; z++) {
			for (int h = 60; h < y; h++) set(l, x, h, z, z > z1 ? Blocks.SPRUCE_PLANKS : Blocks.COBBLESTONE);
			for (int h = y; h < y + 14; h++) set(l, x, h, z, Blocks.AIR);
		}
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			boolean wall = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
			set(l, x, y - 1, z, Blocks.SPRUCE_PLANKS);
			if (!wall) continue;
			for (int h = 0; h < 4; h++) set(l, x, y + h, z, corner ? Blocks.SPRUCE_LOG : h == 0 ? Blocks.STONE_BRICKS : h == 3 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().getBlock() : Blocks.STRIPPED_SPRUCE_WOOD);
		}
		for (int x = x0 + 1; x < x1; x++) for (int z : new int[] { z0, z1 }) set(l, x, y + 3, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
		// A gable along x: steps up from both sides, and the triangles at the ends.
		for (int k = 0; k <= 4; k++) for (int x = x0 - 1; x <= x1 + 1; x++) {
			int h = y + 3 + k;
			if (k < 4) {
				set(l, x, h, z0 - 1 + k, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
				set(l, x, h, z1 + 1 - k, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
				if (x == x0 || x == x1) for (int z = z0 + k; z <= z1 - k; z++) if (k > 0) set(l, x, h, z, Blocks.SPRUCE_PLANKS);
			} else set(l, x, h, (z0 + z1) / 2, Blocks.DARK_OAK_SLAB);
			if (k < 4 && l.getBlockState(new BlockPos(x, h + 1, z1 + 1 - k)).isAir()) set(l, x, h + 1, z0 - 1 + k, Blocks.AIR);
		}
		// Door, windows with shutters, lanterns, a bench, wood for the fire.
		set(l, x1 - 2, y, z1, Blocks.AIR); set(l, x1 - 2, y + 1, z1, Blocks.AIR);
		BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, Direction.NORTH);
		set(l, x1 - 2, y, z1, door);
		set(l, x1 - 2, y + 1, z1, door.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
		join(l, new BlockPos(x0, y + 1, z0 + 3), Blocks.GLASS_PANE.defaultBlockState());
		join(l, new BlockPos(x1, y + 1, z0 + 3), Blocks.GLASS_PANE.defaultBlockState());
		set(l, x0 + 1, y + 2, z1 + 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		set(l, x0 + 5, y + 2, z1 + 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		for (int x : new int[] { x0 + 1, x0 + 5 }) set(l, x, y + 3, z1 + 1, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
		for (int x : new int[] { x0, x1 }) { join(l, new BlockPos(x, y, z1 + 3), Blocks.SPRUCE_FENCE.defaultBlockState()); set(l, x, y + 1, z1 + 3, Blocks.LANTERN); }
		set(l, x0, y, z1 + 1, Blocks.BARREL); set(l, x0 - 1, y, z1 + 1, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X)); set(l, x1, y, z1 + 1, Blocks.POTTED_SPRUCE_SAPLING);
		set(l, x1, y + 2, z1 + 1, Blocks.ORANGE_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.SOUTH));
		for (int h = y + 4; h < y + 10; h++) set(l, x1 - 1, h, z0 + 1, Blocks.STONE_BRICKS);
		set(l, x1 - 1, y + 10, z0 + 1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		// The roof carries snow.
		for (int x = x0 - 1; x <= x1 + 1; x++) if (x != x1 - 1) set(l, x, y + 7, (z0 + z1) / 2, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
	}

	static final List<BlockPos> LOOK_AT_BOARD = List.of(new BlockPos(-747, 64, 676), new BlockPos(-744, 64, 676), new BlockPos(-742, 64, 675));
}
