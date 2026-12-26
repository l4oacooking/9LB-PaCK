package dev.season.workers;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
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

	/** A place on the ground some steps away, if possible where nobody is looking. Never null: at worst the middle itself. */
	static Vec3 unseen(ServerLevel level, Vec3 middle, double least, double most, RandomSource r) {
		Vec3 fallback = null;
		for (int i = 0; i < 24; i++) {
			double turn = r.nextDouble() * Math.PI * 2, far = least + r.nextDouble() * (most - least);
			BlockPos at = BlockPos.containing(middle.x + Math.cos(turn) * far, middle.y, middle.z + Math.sin(turn) * far);
			if (!level.isLoaded(at)) continue;
			// On the ground outside; in a cave or a house at the same height as the middle.
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
			Vec3 spot = Math.abs(ground - middle.y) < 12 ? stand(level, at.atY(ground), 1, 2) : null;
			if (spot == null) spot = stand(level, at, 2, 5);
			if (spot == null) continue;
			if (!seen(level, spot)) return spot;
			fallback = spot;
		}
		if (fallback != null) return fallback;
		Vec3 here = stand(level, BlockPos.containing(middle), 3, 4);
		return here == null ? middle : here;
	}

	/** Whether any player has this place in view. */
	static boolean seen(ServerLevel level, Vec3 spot) {
		Vec3 head = spot.add(0, 1.6, 0);
		for (ServerPlayer p : level.players()) {
			Vec3 way = head.subtract(p.getEyePosition());
			if (p.isSpectator() || way.lengthSqr() > 64 * 64) continue;
			if (p.getLookAngle().dot(way.normalize()) > 0.3 && level.clip(new ClipContext(p.getEyePosition(), head, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) return true;
		}
		return false;
	}

	/** A place beside a village road, not too near to the others, or null while nothing fits. */
	static BlockPos byTheRoad(ServerLevel level, BlockPos middle, List<BlockPos> taken, RandomSource r) {
		BlockPos second = null;
		for (int i = 0; i < 160; i++) {
			int x = middle.getX() + r.nextInt(57) - 28, z = middle.getZ() + r.nextInt(57) - 28;
			if (!level.isLoaded(new BlockPos(x, middle.getY(), z))) continue;
			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(at.getY() - middle.getY()) > 14 || !standable(level, at) || taken.stream().anyMatch(t -> t.distSqr(at) < 36)) continue;
			// Beside the road, not on it: there everybody would run into them.
			for (Direction d : Direction.Plane.HORIZONTAL) if (!road(level, at.below()) && road(level, at.below().relative(d))) return at;
			if (road(level, at.below())) second = at;
			else if (second == null) second = at;
		}
		return second;
	}

	private static boolean road(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).is(Blocks.DIRT_PATH) || level.getBlockState(pos).is(Blocks.SMOOTH_SANDSTONE); }
}
