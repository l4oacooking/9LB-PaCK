package dev.season.workers;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Places to stand. Only looks at a few blocks around, and only where the world is loaded. */
final class Spots {
	private Spots() {}

	private static boolean free(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty(); }

	static boolean standable(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) return false;
		BlockState below = level.getBlockState(pos.below());
		return free(level, pos) && free(level, pos.above()) && below.isFaceSturdy(level, pos.below(), Direction.UP) && !below.is(Blocks.MAGMA_BLOCK) && !below.is(Blocks.CAMPFIRE) && !below.is(Blocks.CACTUS)
			|| free(level, pos) && free(level, pos.above()) && below.is(Blocks.DIRT_PATH) || free(level, pos) && free(level, pos.above()) && below.is(Blocks.FARMLAND);
	}

	/** The nearest place to stand, or null. */
	static Vec3 stand(ServerLevel level, BlockPos near, int wide, int high) {
		BlockPos best = null;
		double least = Double.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(near.offset(-wide, -high, -wide), near.offset(wide, high, wide))) {
			double far = p.distSqr(near);
			if (far < least && standable(level, p)) { least = far; best = p.immutable(); }
		}
		return best == null ? null : Vec3.atBottomCenterOf(best);
	}

	/** A place on the ground some steps away where nobody is looking, or null if there is none right now. */
	static Vec3 unseen(ServerLevel level, Vec3 middle, double least, double most, RandomSource r) {
		boolean sky = level.canSeeSky(BlockPos.containing(middle).above());
		for (int i = 0; i < 24; i++) {
			double turn = r.nextDouble() * Math.PI * 2, far = least + r.nextDouble() * (most - least);
			BlockPos at = BlockPos.containing(middle.x + Math.cos(turn) * far, middle.y, middle.z + Math.sin(turn) * far);
			// Where the world stands still they would stand still as well.
			if (!level.isPositionEntityTicking(at)) continue;
			// On the ground outside; in a cave or a house at the same height as the middle. In the Nether the highest ground is the roof of the world, and nobody belongs there.
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
			boolean high = !level.dimensionType().hasCeiling() && Math.abs(ground - middle.y) < 12;
			Vec3 spot = high && sky ? stand(level, at.atY(ground), 1, 2) : stand(level, at, 2, 5);
			if (spot == null) spot = sky ? stand(level, at, 2, 5) : high ? stand(level, at.atY(ground), 1, 2) : null;
			if (spot != null && !seen(level, spot)) return spot;
		}
		return null;
	}

	/** Whether any player has this place in view, or is so near that they would notice with their back to it. */
	static boolean seen(ServerLevel level, Vec3 spot) { return seen(level, spot, 0); }

	/** @param since who has been in the world for fewer ticks does not count */
	static boolean seen(ServerLevel level, Vec3 spot, int since) {
		Vec3 head = spot.add(0, 1.6, 0);
		for (ServerPlayer p : level.players()) {
			Vec3 way = head.subtract(p.getEyePosition());
			if (p.isSpectator() || p.tickCount < since || way.lengthSqr() > 64 * 64) continue;
			if ((way.lengthSqr() < 12 * 12 || p.getLookAngle().dot(way.normalize()) > 0.3) && level.clip(new ClipContext(p.getEyePosition(), head, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) return true;
		}
		return false;
	}

	/** Whether somebody who stands at one place sees somebody at the other. */
	static boolean open(ServerLevel level, Vec3 a, Vec3 b) {
		return level.clip(new ClipContext(a.add(0, 1.6, 0), b.add(0, 1.6, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
	}

	/**
	 * A place in a village where somebody can live: outside under the sky, beside a road, near a door or a workshop of their trade, and well away from the others. Null while nothing fits.
	 * @param wide how far from the middle to look
	 */
	static BlockPos inTheVillage(ServerLevel level, BlockPos middle, int wide, List<BlockPos> taken, Trade trade, RandomSource r) {
		for (int apart : new int[] { 18, 11, 5 }) {
			BlockPos best = null;
			int most = 0;
			for (int i = 0; i < 60; i++) {
				BlockPos at = outside(level, middle.getX() + r.nextInt(2 * wide + 1) - wide, middle.getZ() + r.nextInt(2 * wide + 1) - wide, middle.getY());
				if (at == null || taken.stream().anyMatch(t -> t.atY(0).distSqr(at.atY(0)) < apart * apart)) continue;
				int good = good(level, at, trade) + r.nextInt(2);
				if (best == null || good > most) { best = at; most = good; }
			}
			// Rather a little nearer to the others than somewhere behind the village.
			if (best != null && (most >= 4 || apart == 5)) return best;
		}
		return null;
	}

	/** Safe natural ground under the open sky, or null: no roof, no field, no water, no edge to fall off. */
	private static BlockPos outside(ServerLevel level, int x, int z, int y) {
		if (!level.isLoaded(new BlockPos(x, y, z))) return null;
		BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		BlockState below = level.getBlockState(at.below());
		if (Math.abs(at.getY() - y) > 14 || !standable(level, at) || !below.is(BlockTags.DIRT) && !below.is(BlockTags.SAND) && !below.is(Blocks.SNOW_BLOCK) && !road(level, at.below())) return null;
		for (Direction d : Direction.Plane.HORIZONTAL) for (int far = 1; far < 4; far += 2) {
			BlockPos side = at.relative(d, far);
			if (!level.isLoaded(side) || at.getY() - level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, side.getX(), side.getZ()) > 3 || level.getFluidState(side.below()).is(FluidTags.LAVA)) return null;
		}
		return at;
	}

	/** How good a place is to live at: the more is going on there, the sooner somebody finds them. */
	private static int good(ServerLevel level, BlockPos at, Trade trade) {
		int good = 0;
		boolean road = false, door = false;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, -2, -2), at.offset(2, 0, 2))) road |= road(level, p);
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(4, 1, 4))) if (!door && level.isLoaded(p)) door = level.getBlockState(p).is(BlockTags.DOORS);
		if (road) good += 3;
		if (door) good += 2;
		// On the road itself everybody would run into them.
		if (road(level, at.below())) good -= 2;
		PoiManager points = level.getPoiManager();
		if (points.getCountInRange(x -> WORK.get(trade).stream().anyMatch(x::is), at, 10, PoiManager.Occupancy.ANY) > 0) good += 3;
		else if (points.getCountInRange(x -> x.is(PoiTypeTags.VILLAGE), at, 8, PoiManager.Occupancy.ANY) > 0) good += 1;
		return good;
	}

	/** Next to whom in the village they like to be: smiths, the fletcher, the fields, the bell, the loom, the stonecutter. */
	private static final Map<Trade, List<ResourceKey<PoiType>>> WORK = Map.of(Trade.MINER, List.of(PoiTypes.TOOLSMITH, PoiTypes.WEAPONSMITH, PoiTypes.ARMORER), Trade.LUMBERJACK, List.of(PoiTypes.FLETCHER), Trade.GARDENER, List.of(PoiTypes.FARMER),
		Trade.NAVVY, List.of(PoiTypes.MEETING), Trade.SHEPHERD, List.of(PoiTypes.SHEPHERD), Trade.MASON, List.of(PoiTypes.MASON));

	private static boolean road(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).is(Blocks.DIRT_PATH) || level.getBlockState(pos).is(Blocks.SMOOTH_SANDSTONE); }
}
