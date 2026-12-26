package dev.season.test.show;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Builds the sets of the scene Folk. All places count from one corner: x to the east, z to the south, y = 0 is the first free block above the ground. */
final class FolkKit {
	private static final Map<String, BlockState> STATES = new HashMap<>();
	final ServerLevel l;
	final BlockPos o;
	final Random r = new Random(7);

	FolkKit(ServerLevel l, BlockPos o) { this.l = l; this.o = o; }

	static BlockState state(ServerLevel l, String s) {
		return STATES.computeIfAbsent(s, k -> { try { return BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK), k, false).blockState(); } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new IllegalArgumentException(k + ": " + e.getMessage()); } });
	}
	BlockPos at(int x, int y, int z) { return o.offset(x, y, z); }
	FolkKit put(int x, int y, int z, String s) { l.setBlock(at(x, y, z), state(l, s), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS); return this; }
	FolkKit fill(int x0, int y0, int z0, int x1, int y1, int z1, String s) { for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) put(x, y, z, s); return this; }
	/** Fences, panes, walls and stairs take the shape they would have if a player had put them there. */
	void join(int x0, int y0, int z0, int x1, int y1, int z1) {
		for (BlockPos p : BlockPos.betweenClosed(at(x0, y0, z0), at(x1, y1, z1))) {
			BlockState s = l.getBlockState(p);
			if (s.getBlock() instanceof FenceBlock || s.getBlock() instanceof IronBarsBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof StairBlock)
				l.setBlock(p.immutable(), Block.updateFromNeighbourShapes(s, l, p.immutable()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}
	String any(String... all) { return all[r.nextInt(all.length)]; }
	/** Height of the ground there, counted like y. */
	int ground(int x, int z) { return l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, o.getX() + x, o.getZ() + z) - o.getY(); }

	/** Grass and flowers on everything that is grass and free. */
	void meadow(int x0, int z0, int x1, int z1, double much) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			int y = ground(x, z);
			if (r.nextDouble() > much || !l.getBlockState(at(x, y - 1, z)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || !l.getBlockState(at(x, y, z)).isAir()) continue;
			put(x, y, z, any("short_grass", "short_grass", "short_grass", "short_grass", "fern", "poppy", "dandelion", "oxeye_daisy", "cornflower", "azure_bluet", "allium"));
		}
	}

	/** A post with a lantern on an arm. dir: where the arm points, 1 east, -1 west. */
	void lamp(int x, int y, int z, int dir) {
		put(x, y, z, "cobblestone_wall");
		fill(x, y + 1, z, x, y + 3, z, "spruce_fence");
		put(x + dir, y + 3, z, "spruce_fence");
		put(x + dir, y + 2, z, "lantern[hanging=true]");
		join(x - 1, y, z - 1, x + 1, y + 3, z + 1);
	}

	/**
	 * A small half-timbered house. The front looks south. x 0 to 10, z -8 to 0, the porch reaches to z = 3. The floor is one block above the ground.
	 * The door is at 5, 1, 0; the home sign belongs at 4, 2, 1; the bed is at 8, 1, -7 (head) and -6 (foot).
	 */
	void cottage() {
		String wall = "calcite", post = "stripped_dark_oak_log[axis=y]", floor = "spruce_planks";
		// The base.
		for (int x = 0; x <= 10; x++) for (int z = -8; z <= 0; z++) {
			boolean edge = x == 0 || x == 10 || z == 0 || z == -8;
			put(x, 0, z, edge ? any("stone_bricks", "cobblestone", "mossy_cobblestone", "stone_bricks", "cracked_stone_bricks") : (x + z & 1) == 0 && x > 2 ? "spruce_planks" : floor);
			put(x, -1, z, "cobblestone");
		}
		// The walls with their beams.
		for (int y = 1; y <= 4; y++) for (int x = 0; x <= 10; x++) for (int z = -8; z <= 0; z++) {
			if (x != 0 && x != 10 && z != 0 && z != -8) { put(x, y, z, "air"); continue; }
			boolean front = z == 0 || z == -8, corner = front && (x == 0 || x == 10), mid = front ? x == 3 || x == 7 : z == -4;
			put(x, y, z, corner || mid ? post : y == 4 ? front ? "stripped_dark_oak_log[axis=x]" : "stripped_dark_oak_log[axis=z]" : wall);
		}
		// Windows: two by two on the front, on the back and on both sides.
		for (int x : new int[] { 1, 2, 8, 9 }) fill(x, 2, 0, x, 3, 0, "glass_pane");
		for (int x : new int[] { 4, 5, 6 }) fill(x, 2, -8, x, 3, -8, "glass_pane");
		for (int z : new int[] { -2, -3, -5, -6 }) fill(10, 2, z, 10, 3, z, "glass_pane");
		for (int z : new int[] { -2 }) fill(0, 2, z, 0, 3, z, "glass_pane");
		// The gables and the roof.
		for (int i = 0; i <= 5; i++) {
			int y = 4 + i;
			for (int z = -9; z <= 1; z++) {
				String tile = z == 1 || z == -9 ? "dark_oak_stairs" : "deepslate_tile_stairs";
				put(-1 + i, y, z, tile + "[facing=east,half=bottom]");
				put(11 - i, y, z, tile + "[facing=west,half=bottom]");
				if (i > 0) for (int x = i; x <= 10 - i; x++) if (z > -9 && z < 1) {
					boolean gable = z == 0 || z == -8;
					put(x, y, z, !gable ? "air" : x == 5 || Math.abs(x - 5) == 6 - i - 1 && i < 4 ? post : wall);
				}
			}
		}
		for (int z = -9; z <= 1; z++) { put(5, 9, z, z == 1 || z == -9 ? "dark_oak_planks" : "deepslate_tiles"); put(5, 10, z, z == 1 || z == -9 ? "dark_oak_slab" : "deepslate_tile_slab"); }
		// The rakes at both ends, put once more in the right order: the upper stair and the lower one below it.
		for (int z : new int[] { 1, -9 }) for (int i = 0; i <= 4; i++) {
			put(-1 + i, 4 + i, z, "dark_oak_stairs[facing=east,half=bottom]");
			put(11 - i, 4 + i, z, "dark_oak_stairs[facing=west,half=bottom]");
			put(i, 4 + i, z, "dark_oak_stairs[facing=west,half=top]");
			put(10 - i, 4 + i, z, "dark_oak_stairs[facing=east,half=top]");
		}
		// A window in the gable with a lamp behind it.
		for (int z : new int[] { 0, -8 }) { fill(4, 6, z, 6, 6, z, "stripped_dark_oak_log[axis=x]"); put(5, 7, z, "yellow_stained_glass"); put(5, 8, z, post); }
		put(5, 6, 1, "dark_oak_trapdoor[facing=south,half=top,open=false]");
		put(5, 7, -1, "lantern[hanging=false]"); put(5, 6, -1, "spruce_slab[type=top]");
		// The door, the porch and its roof.
		put(5, 1, 0, "spruce_door[facing=north,half=lower,hinge=left]"); put(5, 2, 0, "spruce_door[facing=north,half=upper,hinge=left]");
		put(5, 3, 0, "stripped_dark_oak_log[axis=x]"); put(4, 3, 0, wall); put(6, 3, 0, wall);
		fill(3, 0, 1, 7, 0, 2, "spruce_planks");
		put(4, 0, 3, "spruce_stairs[facing=north]").put(5, 0, 3, "spruce_stairs[facing=north]").put(6, 0, 3, "spruce_stairs[facing=north]");
		for (int x : new int[] { 3, 7 }) { fill(x, 1, 2, x, 3, 2, "spruce_fence"); }
		for (int x = 2; x <= 8; x++) { put(x, 4, 1, "deepslate_tile_slab[type=top]"); put(x, 4, 2, "deepslate_tile_slab[type=top]"); put(x, 4, 3, "deepslate_tile_stairs[facing=north,half=bottom]"); }
		put(4, 3, 2, "lantern[hanging=true]"); put(6, 3, 2, "lantern[hanging=true]");
		// Flower beds below the windows.
		for (int x : new int[] { 0, 1, 2, 8, 9, 10 }) {
			put(x, 0, 1, "grass_block");
			put(x, 0, 2, "spruce_trapdoor[facing=south,half=bottom,open=true]");
		}
		put(-1, 0, 1, "spruce_trapdoor[facing=west,half=bottom,open=true]"); put(11, 0, 1, "spruce_trapdoor[facing=east,half=bottom,open=true]");
		put(0, 1, 1, "flowering_azalea_leaves[persistent=true]").put(1, 1, 1, "allium").put(2, 1, 1, "red_tulip").put(8, 1, 1, "red_tulip").put(9, 1, 1, "oxeye_daisy").put(10, 1, 1, "azalea_leaves[persistent=true]");
		// The chimney on the west side.
		for (int y = 0; y <= 11; y++) for (int z = -5; z <= -4; z++) put(-1, y, z, any("bricks", "bricks", "bricks", "stone_bricks"));
		put(-1, 12, -5, "campfire[lit=true]").put(-1, 12, -4, "brick_slab");
		// Small things around it.
		put(8, 0, 3, "barrel[facing=up]").put(7, 1, 1, "potted_fern").put(3, 1, 1, "potted_azalea_bush");
		put(12, 0, -5, "composter[level=6]").put(12, 0, -6, "hay_block[axis=x]").put(12, 0, -7, "hay_block[axis=y]").put(12, 1, -7, "pumpkin");
		// A lamp on the east side, or the corner would be dark.
		put(11, 3, -4, "spruce_trapdoor[facing=east,half=top,open=false]").put(11, 2, -4, "lantern[hanging=true]");
		inside();
		join(-2, 0, -10, 13, 12, 4);
	}

	private void inside() {
		// The fireplace.
		for (int z = -6; z <= -3; z++) for (int y = 1; y <= 3; y++) put(1, y, z, "bricks");
		put(1, 1, -5, "campfire[lit=true,facing=east]").put(1, 1, -4, "campfire[lit=true,facing=east]").put(1, 2, -5, "air").put(1, 2, -4, "air");
		for (int z = -6; z <= -3; z++) put(1, 4, z, "brick_slab[type=bottom]");
		put(1, 3, -5, "stripped_spruce_log[axis=z]").put(1, 3, -4, "stripped_spruce_log[axis=z]");
		put(2, 1, -5, "iron_bars").put(2, 1, -4, "iron_bars");
		// The bed in the corner.
		put(8, 1, -7, "red_bed[facing=north,part=head]").put(8, 1, -6, "red_bed[facing=north,part=foot]");
		put(9, 1, -7, "barrel[facing=up]").put(9, 2, -7, "lantern").put(7, 1, -7, "spruce_stairs[facing=north]").put(9, 1, -6, "spruce_trapdoor[facing=north,half=bottom,open=true]");
		// Books along the back wall.
		for (int x : new int[] { 2, 3 }) fill(x, 1, -7, x, 3, -7, "bookshelf");
		put(2, 4, -7, "potted_fern").put(3, 4, -7, "candle[candles=3,lit=true]");
		put(4, 1, -7, "chest[facing=south]").put(5, 1, -7, "chest[facing=south]").put(6, 1, -7, "potted_poppy");
		// The carpet and the table.
		for (int x = 3; x <= 6; x++) for (int z = -5; z <= -3; z++) put(x, 1, z, x == 3 || x == 6 || z == -5 || z == -3 ? "red_carpet" : "orange_carpet");
		put(9, 1, -2, "spruce_fence").put(9, 2, -2, "cake").put(9, 1, -1, "crafting_table").put(8, 1, -1, "furnace[facing=north,lit=true]").put(9, 1, -3, "spruce_stairs[facing=south]");
		put(9, 1, -4, "potted_red_tulip").put(1, 1, -1, "barrel[facing=east]").put(1, 2, -1, "potted_flowering_azalea_bush").put(1, 1, -2, "loom[facing=east]");
		put(2, 1, -1, "white_wool");
		// Beams with lanterns.
		for (int z : new int[] { -2, -6 }) { for (int x = 1; x <= 9; x++) put(x, 5, z, "stripped_dark_oak_log[axis=x]"); put(3, 4, z, "lantern[hanging=true]").put(7, 4, z, "lantern[hanging=true]"); }
	}

	/** Path, fence, lamps and bushes in front of the house. */
	void garden() {
		int[][] way = { { 5, 4 }, { 5, 5 }, { 5, 6 }, { 6, 7 }, { 6, 8 }, { 7, 9 }, { 7, 10 }, { 8, 11 }, { 8, 12 }, { 9, 13 }, { 9, 14 }, { 9, 15 } };
		for (int[] w : way) for (int d = -1; d <= 1; d++) { int y = ground(w[0] + d, w[1]); put(w[0] + d, y - 1, w[1], d != 0 && r.nextInt(3) == 0 ? any("coarse_dirt", "gravel", "grass_block") : any("dirt_path", "dirt_path", "dirt_path", "gravel", "cobblestone")); }
		for (int x = -4; x <= 16; x++) if (Math.abs(x - 7) > 1) { int y = ground(x, 10); put(x, y, 10, "spruce_fence"); }
		for (int z = -2; z <= 10; z++) put(-4, ground(-4, z), z, "spruce_fence");
		for (int x : new int[] { 5, 9 }) { int y = ground(x, 10); y = l.getBlockState(at(x, y - 1, 10)).getBlock() instanceof FenceBlock ? y - 1 : y; fill(x, y, 10, x, y + 1, 10, "cobblestone_wall"); put(x, y + 2, 10, "lantern"); }
		join(-5, -3, -3, 17, 6, 11);
		for (int[] b : new int[][] { { -2, 2 }, { -2, 3 }, { -3, 1 }, { 16, -1 }, { 17, -1 }, { 17, -2 }, { 13, -9 }, { -2, -8 } }) { int y = ground(b[0], b[1]); put(b[0], y, b[1], any("azalea_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "oak_leaves[persistent=true]")); }
		lamp(15, 0, -7, -1);
		lamp(1, 0, 6, 1);
	}

	/** A round square for the town stone, which belongs at cx, 1, cz. */
	void square(int cx, int cz) {
		for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
			double far = Math.hypot(x, z);
			if (far > 6.3) continue;
			put(cx + x, 0, cz + z, "air");
			put(cx + x, -1, cz + z, far > 5.3 ? any("cobblestone", "mossy_cobblestone", "stone_bricks") : far > 4.2 && far <= 5.3 ? "polished_andesite" : far < 2.3 ? "stone_bricks" : any("stone_bricks", "stone_bricks", "cracked_stone_bricks", "andesite", "gravel", "mossy_stone_bricks"));
		}
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(cx + x, 0, cz + z, x == 0 && z == 0 ? "chiseled_stone_bricks" : x == 0 ? "stone_brick_stairs[facing=" + (z < 0 ? "south" : "north") + "]" : z == 0 ? "stone_brick_stairs[facing=" + (x < 0 ? "east" : "west") + "]" : "stone_brick_slab");
		for (int[] d : new int[][] { { -4, -3 }, { 4, -3 }, { -4, 3 }, { 4, 3 } }) lamp(cx + d[0], 0, cz + d[1], d[0] < 0 ? 1 : -1);
		// Two benches and two flower beds.
		for (int side : new int[] { -1, 1 }) {
			for (int z = -1; z <= 1; z++) put(cx + 5 * side, 0, cz + z, "spruce_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=bottom]");
			for (int x = 2; x <= 3; x++) { put(cx + x * side, 0, cz - 4, "moss_block"); put(cx + x * side, 1, cz - 4, any("red_tulip", "allium", "cornflower", "oxeye_daisy", "orange_tulip")); put(cx + x * side, 0, cz - 3, "spruce_trapdoor[facing=south,half=bottom,open=true]"); }
			put(cx + 4 * side, 0, cz - 4, "flowering_azalea_leaves[persistent=true]");
		}
		put(cx - 5, 0, cz + 2, "barrel[facing=up]").put(cx - 5, 1, cz + 2, "potted_blue_orchid").put(cx + 5, 0, cz + 2, "hay_block[axis=x]").put(cx + 5, 0, cz - 2, "campfire[lit=true]");
	}
}
