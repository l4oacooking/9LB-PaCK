package dev.season.concerts;

import dev.season.concerts.Tour.Place;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Finds a place where somebody can stand without falling, burning or being stuck in a wall. */
final class Spots {
	private static final int WIDE = 6, HIGH = 5;
	private static final List<BlockPos> AROUND = new ArrayList<>();
	static {
		for (int y = -HIGH; y <= HIGH; y++) for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) AROUND.add(new BlockPos(x, y, z));
		// To the side is better than up or down.
		AROUND.sort(Comparator.comparingInt(p -> p.getX() * p.getX() + p.getZ() * p.getZ() + 3 * p.getY() * p.getY()));
	}

	private Spots() {}

	/** The exact place if it is still free, else the nearest one, or null. */
	static Place near(ServerLevel level, Place at, ServerPlayer p) {
		if (good(level, at.x(), at.y(), at.z(), p)) return at;
		BlockPos middle = BlockPos.containing(at.x(), at.y() + .1, at.z());
		for (BlockPos o : AROUND) {
			BlockPos b = middle.offset(o);
			double y = b.getY() + Math.max(0, level.getBlockState(b).getCollisionShape(level, b).max(net.minecraft.core.Direction.Axis.Y));
			if (y <= b.getY() + .6 && good(level, b.getX() + .5, y, b.getZ() + .5, p)) return new Place(at.level(), b.getX() + .5, y, b.getZ() + .5, at.yaw(), at.pitch());
		}
		return null;
	}

	private static boolean good(ServerLevel level, double x, double y, double z, ServerPlayer p) {
		if (y < level.getMinY() + 1 || y > level.getMaxY() || !level.getWorldBorder().isWithinBounds(x, z)) return false;
		AABB body = p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(x, y, z).deflate(.001);
		if (!level.noBlockCollision(p, body)) return false;
		for (BlockPos b : BlockPos.betweenClosed(body)) {
			BlockState s = level.getBlockState(b);
			if (s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE) || s.is(BlockTags.PORTALS) || s.is(Blocks.POWDER_SNOW)) return false;
		}
		// Something to stand on, or water to swim in.
		BlockPos feet = BlockPos.containing(x, y + .1, z), under = BlockPos.containing(x, y - .3, z);
		if (level.getFluidState(feet).is(FluidTags.WATER)) return true;
		BlockState floor = level.getBlockState(under);
		return !level.noBlockCollision(p, body.move(0, -.3, 0)) && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS) && !floor.is(BlockTags.CAMPFIRES);
	}
}
