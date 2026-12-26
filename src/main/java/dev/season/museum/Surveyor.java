package dev.season.museum;

import dev.season.museum.Land.Ground;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Looks at the real land for a treasure map. Only at chunks that are there; the rest stays empty paper. About a millisecond. */
final class Surveyor {
	private Surveyor() {}

	/** @param x0 the block in the upper left corner */
	static Land land(ServerLevel level, int x0, int z0) {
		int n = Land.SIZE;
		int[] ground = new int[n * n], height = new int[n * n];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int bx = x0 + x * Land.STEP + Land.STEP / 2, bz = z0 + y * Land.STEP + Land.STEP / 2, i = y * n + x;
			LevelChunk chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
			if (chunk == null) continue;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx & 15, bz & 15), bz);
			ground[i] = look(level, chunk, p).ordinal();
			height[i] = p.getY();
		}
		return Land.of((x, y) -> ground[y * n + x], (x, y) -> height[y * n + x]);
	}

	/** What a bird would see here. Leaves the place at the height of the ground. */
	private static Ground look(ServerLevel level, LevelChunk chunk, BlockPos.MutableBlockPos p) {
		Ground cover = null;
		for (int down = 0; p.getY() > level.getMinY() && down < 48; down++, p.move(0, -1, 0)) {
			BlockState s = chunk.getBlockState(p);
			if (s.isAir()) continue;
			if (s.getFluidState().is(FluidTags.WATER)) return cover != null ? cover : chunk.getBlockState(p.below(5)).getFluidState().is(FluidTags.WATER) ? Ground.DEEP : Ground.WATER;
			if (s.getFluidState().is(FluidTags.LAVA)) return Ground.LAVA;
			// Below a tree the ground goes on; its height counts, not that of the crown.
			if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.getBlock() instanceof HugeMushroomBlock || s.is(Blocks.BAMBOO) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.CHORUS_PLANT) || s.is(Blocks.CHORUS_FLOWER)) {
				if (cover == null) cover = s.is(Blocks.SPRUCE_LEAVES) || s.is(BlockTags.SPRUCE_LOGS) ? Ground.PINE : Ground.TREE;
				continue;
			}
			if (s.is(Blocks.CACTUS)) { cover = Ground.CACTUS; continue; }
			if (s.getBlock() instanceof CropBlock) return Ground.FIELD;
			if (s.is(Blocks.SNOW)) { if (cover == null) cover = Ground.SNOW; continue; }
			// Grass, flowers, torches and the like.
			if (s.getCollisionShape(level, p).isEmpty()) continue;
			return cover != null ? cover : ground(s.getBlock(), s, s.getMapColor(level, p));
		}
		return cover != null ? cover : Ground.UNKNOWN;
	}

	private static Ground ground(Block b, BlockState s, MapColor color) {
		if (b == Blocks.DIRT_PATH) return Ground.PATH;
		if (b == Blocks.FARMLAND || b == Blocks.PUMPKIN || b == Blocks.MELON || b == Blocks.HAY_BLOCK) return Ground.FIELD;
		if (b == Blocks.MUD || b == Blocks.MUDDY_MANGROVE_ROOTS || b == Blocks.CLAY || b == Blocks.LILY_PAD) return Ground.MARSH;
		if (s.is(BlockTags.SAND)) return Ground.SAND;
		if (s.is(BlockTags.ICE)) return Ground.ICE;
		if (s.is(BlockTags.SNOW)) return Ground.SNOW;
		if (s.is(BlockTags.DIRT) || b == Blocks.MOSS_CARPET || b == Blocks.PALE_MOSS_CARPET || b == Blocks.LEAF_LITTER) return Ground.GRASS;
		if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.STONE_ORE_REPLACEABLES) || s.is(BlockTags.BADLANDS_TERRACOTTA) || b == Blocks.GRAVEL || b == Blocks.CALCITE || b == Blocks.DRIPSTONE_BLOCK || b == Blocks.END_STONE || b == Blocks.OBSIDIAN || b == Blocks.MAGMA_BLOCK
			|| b == Blocks.SANDSTONE || b == Blocks.RED_SANDSTONE || b == Blocks.SMOOTH_BASALT || b == Blocks.COAL_ORE || b == Blocks.IRON_ORE || b == Blocks.COPPER_ORE || b == Blocks.EMERALD_ORE) return Ground.ROCK;
		if (s.is(BlockTags.CORAL_BLOCKS) || b == Blocks.BEE_NEST || b == Blocks.AZALEA || b == Blocks.FLOWERING_AZALEA || color == MapColor.PLANT || color == MapColor.GRASS) return Ground.GRASS;
		// Whatever is left was put there by somebody.
		return Ground.HOUSE;
	}

	/** How deep this place lies below the usual height of the grass around it, in words. The hole somebody has just dug does not count. */
	static String depth(ServerLevel level, BlockPos pos) {
		int[] h = new int[24];
		int n = 0, wet = 0;
		for (int dx = -6; dx <= 6; dx += 3) for (int dz = -6; dz <= 6; dz += 3) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() + dx >> 4, pos.getZ() + dz >> 4);
			if (chunk == null || dx == 0 && dz == 0) continue;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(pos.getX() + dx, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX() + dx & 15, pos.getZ() + dz & 15), pos.getZ() + dz);
			// In water the bottom counts, not the waves.
			if (look(level, chunk, p).wet()) { wet++; while (p.getY() > level.getMinY() && chunk.getFluidState(p).is(FluidTags.WATER)) p.move(0, -1, 0); }
			h[n++] = p.getY();
		}
		if (n == 0) return Words.depth(0);
		java.util.Arrays.sort(h, 0, n);
		int below = h[n / 2] - pos.getY();
		return wet * 2 > n ? Words.sunk(below) : Words.depth(below);
	}
}
