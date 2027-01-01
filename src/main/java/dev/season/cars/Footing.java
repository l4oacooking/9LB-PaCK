package dev.season.cars;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What a car finds in the world: how high the ground is under a wheel, what it is made of, and whether something is in the way. Only ever looks, never changes a block. */
final class Footing {
	/** As high as a car climbs: one block and the edge of a path. */
	static final double CLIMB = 1.1;
	private static final int DEEP = 5;

	private Footing() {}

	/** The highest ground at this place that is not above {@code top}, or far below it if there is none. */
	static double ground(Level level, double x, double z, double top) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		double lx = x - bx, lz = z - bz;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int y = Mth.floor(top); y >= Mth.floor(top) - DEEP; y--) {
			BlockState s = level.getBlockState(at.set(bx, y, bz));
			if (s.isAir()) continue;
			VoxelShape shape = s.getCollisionShape(level, at, CollisionContext.empty());
			double best = Double.NEGATIVE_INFINITY;
			for (AABB b : shape.toAabbs()) if (lx >= b.minX && lx <= b.maxX && lz >= b.minZ && lz <= b.maxZ && y + b.maxY <= top + 1e-6) best = Math.max(best, y + b.maxY);
			if (best > Double.NEGATIVE_INFINITY) return best;
		}
		return top - DEEP - 1;
	}

	/** What is under the middle of the car. Roads are everything hard: stone, planks, bricks, paths. */
	static Ground kind(Level level, double x, double y, double z) {
		BlockPos at = BlockPos.containing(x, y - .05, z);
		BlockState s = level.getBlockState(at);
		if (s.isAir()) s = level.getBlockState(at.below());
		if (s.is(BlockTags.ICE)) return Ground.ICE;
		if (s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SOUL_SAND) || s.is(net.minecraft.world.level.block.Blocks.MUD)) return Ground.LOOSE;
		if (s.is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) return Ground.ROAD;
		if (s.is(BlockTags.DIRT) || s.is(net.minecraft.world.level.block.Blocks.FARMLAND)) return Ground.GRASS;
		return Ground.ROAD;
	}

	static boolean deepWater(Level level, double x, double y, double z) { return level.getFluidState(BlockPos.containing(x, y + .8, z)).is(FluidTags.WATER) || level.getFluidState(BlockPos.containing(x, y + .3, z)).is(FluidTags.LAVA); }

	/** Only blocks count. The level's own question also finds cars, and this car first of all. */
	static boolean inBlock(Level level, AABB box) { for (VoxelShape s : level.getBlockCollisions(null, box)) if (!s.isEmpty()) return true; return false; }

	/** Whether the body would be inside something here. {@code front} and {@code rear}: height of the ground at the two axles. What a wheel can climb is not in the way. */
	static boolean blocked(Level level, Model m, double x, double z, double yaw, double front, double rear) {
		double fx = -Math.sin(yaw), fz = Math.cos(yaw), half = m.length / 2 - .25, side = m.width / 2 - .25;
		int n = (int) Math.ceil(half * 2 / .7);
		for (int i = 0; i <= n; i++) {
			double along = -half + 2 * half * i / n, t = Mth.clamp(along / m.wheelbase + .5, 0, 1), y = rear + (front - rear) * t;
			for (int s = -1; s <= 1; s++) {
				double px = x + fx * along + fz * side * s, pz = z + fz * along - fx * side * s;
				AABB box = new AABB(px - .22, y + CLIMB + .02, pz - .22, px + .22, y + Math.max(m.height, CLIMB + .3), pz + .22);
				if (inBlock(level, box)) return true;
			}
		}
		return false;
	}
}
