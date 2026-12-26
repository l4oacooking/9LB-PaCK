package dev.season.games;

import dev.season.games.Colosseum.Mat;
import dev.season.games.Colosseum.Spot;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Builds the arena of the monster waves, a part of it every tick, and mends it between the waves. */
final class Mason {
	private static final int PER_TICK = 3000;

	private final ServerLevel level;
	private final BlockPos base;
	private final List<Map.Entry<Spot, Mat>> stones;
	private int next;
	private boolean mending;
	private final Colosseum plan;

	Mason(ServerLevel level, BlockPos base, Colosseum plan) {
		this.level = level;
		this.base = base;
		this.plan = plan;
		// From the bottom up, so that sand always has something to lie on.
		stones = plan.plan().entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<Spot, Mat> e) -> e.getKey().y()).thenComparingInt(e -> e.getKey().x())).toList();
	}

	BlockPos at(Spot s) { return base.offset(s.x(), s.y(), s.z()); }

	private static BlockState seat(Direction back) { return Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back); }

	static BlockState block(Mat m) {
		return switch (m) {
			case SAND -> Blocks.SAND.defaultBlockState();
			case SAND_DARK -> Blocks.PACKED_MUD.defaultBlockState();
			case UNDER -> Blocks.SANDSTONE.defaultBlockState();
			// Creepers dig deep. Nobody shall fall out of the world because of them.
			case ROCK -> Blocks.BEDROCK.defaultBlockState();
			case WALL, WALL_OLD, WALL_FOOT -> (m == Mat.WALL ? Blocks.STONE_BRICKS : m == Mat.WALL_OLD ? Blocks.CRACKED_STONE_BRICKS : Blocks.POLISHED_DEEPSLATE).defaultBlockState();
			case WALL_TOP -> Blocks.CUT_SANDSTONE.defaultBlockState();
			case PILLAR -> Blocks.CHISELED_SANDSTONE.defaultBlockState();
			case LAMP -> Blocks.WAXED_COPPER_BULB.defaultBlockState().setValue(CopperBulbBlock.LIT, true);
			case BARS_X -> Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
			case BARS_Z -> Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
			case FLOOR_DARK -> Blocks.DEEPSLATE_TILES.defaultBlockState();
			case SEAT_NORTH -> seat(Direction.NORTH);
			case SEAT_SOUTH -> seat(Direction.SOUTH);
			case SEAT_WEST -> seat(Direction.WEST);
			case SEAT_EAST -> seat(Direction.EAST);
			case STEP -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
			case RISER -> Blocks.STONE_BRICKS.defaultBlockState();
			case CROWN -> Blocks.CUT_SANDSTONE.defaultBlockState();
			case POLE -> Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState();
			case FLAG_A -> Blocks.RED_WOOL.defaultBlockState();
			case FLAG_B -> Blocks.YELLOW_WOOL.defaultBlockState();
			case STAND -> Blocks.CHISELED_SANDSTONE.defaultBlockState();
			case LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
			case HUNG_LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
		};
	}

	/** The next part. True when all of it stands. */
	boolean build() {
		for (int i = 0; i < PER_TICK && next < stones.size(); i++) {
			Map.Entry<Spot, Mat> s = stones.get(next++);
			if (mending && !plan.mend(s.getKey(), s.getValue())) continue;
			BlockState want = block(s.getValue());
			BlockPos pos = at(s.getKey());
			if (!mending || !level.getBlockState(pos).is(want.getBlock())) level.setBlock(pos, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		return next >= stones.size();
	}

	/** Starts to put back what creepers took away; call {@link #build} until it is done. */
	void mend() { next = 0; mending = true; }

	void gates(boolean open) {
		for (int side = 0; side < 4; side++) for (Spot s : plan.bars(side)) level.setBlock(at(s), open ? Blocks.AIR.defaultBlockState() : block(side < 2 ? Mat.BARS_Z : Mat.BARS_X), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}
}
