package dev.season.test.show;

import dev.season.Season;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Builds with short words: put(x, y, z, "oak_stairs[facing=east]"), with several blocks to choose from as "stone|andesite". "_" leaves what is there.
 * x to the east, z to the south, y 0 is the first block above the ground; everything turns with the kit.
 */
final class TownKit {
	final ServerLevel l;
	final BlockPos o;
	final Rotation r;
	/** Everything that was set, for {@link #joined}. */
	private final LongOpenHashSet set;
	private static final Map<String, BlockState> KNOWN = new HashMap<>();
	private static final Map<String, String[]> SPLIT = new HashMap<>();

	private TownKit(ServerLevel l, BlockPos o, Rotation r, LongOpenHashSet set) { this.l = l; this.o = o; this.r = r; this.set = set; }
	TownKit(ServerLevel l, BlockPos o) { this(l, o, Rotation.NONE, new LongOpenHashSet()); }
	/** The same, with its zero somewhere else and turned. What looks south looks to the west with CLOCKWISE_90, to the east with COUNTERCLOCKWISE_90. */
	TownKit at(int x, int y, int z, Rotation turn) { return new TownKit(l, pos(x, y, z), r.getRotated(turn), set); }
	TownKit at(int x, int y, int z) { return at(x, y, z, Rotation.NONE); }

	BlockPos pos(int x, int y, int z) { return o.offset(new BlockPos(x, y, z).rotate(r)); }
	BlockState get(int x, int y, int z) { return l.getBlockState(pos(x, y, z)); }

	static BlockState state(String s) {
		return KNOWN.computeIfAbsent(s, k -> {
			try { return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, k, false).blockState(); }
			catch (Exception e) { Season.LOG.info("SCENE NOTE no such block: {} {}", k, e.getMessage()); return Blocks.AIR.defaultBlockState(); }
		});
	}
	/** The same number for the same place, so that the town looks the same every time. */
	int luck(int x, int y, int z, int n) { long h = x * 73428767L ^ y * 912931L ^ z * 42317861L ^ 0x5DEECE66DL; h ^= h >>> 17; h *= 0x9E3779B97F4A7C15L; h ^= h >>> 29; return (int) Long.remainderUnsigned(h, n); }

	TownKit put(int x, int y, int z, String what) {
		String[] all = SPLIT.computeIfAbsent(what, w -> w.split("\\|"));
		BlockPos at = pos(x, y, z);
		String s = all.length == 1 ? all[0] : all[luck(at.getX(), at.getY(), at.getZ(), all.length)];
		if (s.equals("_")) return this;
		l.setBlock(at, state(s).rotate(r), 18);
		set.add(at.asLong());
		return this;
	}
	TownKit fill(int x0, int y0, int z0, int x1, int y1, int z1, String what) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) put(x, y, z, what);
		return this;
	}
	/** Only the four sides. */
	TownKit ring(int x0, int y0, int z0, int x1, int y1, int z1, String what) {
		for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1) put(x, y, z, what);
		return this;
	}
	TownKit posts(int x0, int y0, int z0, int x1, int y1, int z1, String what) { for (int x : new int[] { x0, x1 }) for (int z : new int[] { z0, z1 }) fill(x, y0, z, x, y1, z, what); return this; }

	/** Fences, walls, panes and stairs find their neighbours, as if they had been placed by hand. */
	void joined() {
		for (int i = 0; i < 2; i++) for (long p : set.toLongArray()) {
			BlockPos at = BlockPos.of(p);
			BlockState s = l.getBlockState(at);
			Block b = s.getBlock();
			if (!(b instanceof FenceBlock || b instanceof WallBlock || b instanceof IronBarsBlock || b instanceof StairBlock || b instanceof FenceGateBlock)) continue;
			BlockState n = Block.updateFromNeighbourShapes(s, l, at);
			if (n != s && !n.isAir()) l.setBlock(at, n, 18);
		}
	}

	// ---- land ----

	static boolean natural(BlockState s) { return s.isSolidRender() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES); }
	/** The first free block above the real ground, without trees and water. */
	static int ground(ServerLevel l, int x, int z) {
		int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		while (y > l.getMinY() + 1 && !natural(l.getBlockState(new BlockPos(x, y - 1, z)))) y--;
		return y;
	}

	/** Makes even ground from (x0, z0) to (x1, z1), which goes over into the land within so many blocks. Below the sea there stays a shore. */
	void land(int x0, int z0, int x1, int z1, int soft) {
		loaded(x0 - soft - 12, z0 - soft - 12, x1 + soft + 12, z1 + soft + 12);
		int g = o.getY();
		for (int x = x0 - soft - 3; x <= x1 + soft + 3; x++) for (int z = z0 - soft - 3; z <= z1 + soft + 3; z++) {
			double far = far(x, z, x0, z0, x1, z1), t = Math.clamp(far / soft, 0, 1);
			if (t >= 1) continue;
			t = t * t * (3 - 2 * t);
			int was = ground(l, o.getX() + x, o.getZ() + z);
			column(x, z, was, (int) Math.round(g + (was - g) * t), far > 0);
		}
		// What is left of trees that stood at the edge.
		for (int x = x0 - soft - 10; x <= x1 + soft + 10; x++) for (int z = z0 - soft - 10; z <= z1 + soft + 10; z++) { double far = far(x, z, x0, z0, x1, z1); if (far >= soft && far <= soft + 9) prune(x, z); }
	}
	/** Digs a lake with soft, uneven shores. Its water is as high as the sea. */
	void lake(int cx, int cz, int rx, int rz) {
		loaded(cx - rx - 24, cz - rz - 24, cx + rx + 24, cz + rz + 24);
		int sea = l.getSeaLevel();
		for (int x = cx - rx - 22; x <= cx + rx + 22; x++) for (int z = cz - rz - 22; z <= cz + rz + 22; z++) {
			double d = shore(x, z, cx, cz, rx, rz);
			if (d >= 1.4) continue;
			int was = ground(l, o.getX() + x, o.getZ() + z);
			if (d < 1) column(x, z, was, Math.min(was, (int) Math.round(sea - 1 - Math.min(6, (1 - d) * 22))), true);
			else { double t = (d - 1) / .4; column(x, z, was, (int) Math.round(sea + (Math.max(was, sea) - sea) * t * t * (3 - 2 * t)), true); }
		}
		for (int x = cx - rx - 30; x <= cx + rx + 30; x++) for (int z = cz - rz - 30; z <= cz + rz + 30; z++) { double d = shore(x, z, cx, cz, rx, rz); if (d >= 1.4 && d < 1.7) prune(x, z); }
		// Reeds and water lilies.
		for (int x = cx - rx; x <= cx + rx; x++) for (int z = cz - rz; z <= cz + rz; z++) {
			BlockPos top = new BlockPos(o.getX() + x, sea - 1, o.getZ() + z);
			double d = shore(x, z, cx, cz, rx, rz);
			if (l.getBlockState(top).is(Blocks.WATER) && d > .86 && luck(x, 5, z, 11) == 0) l.setBlock(top.above(), Blocks.LILY_PAD.defaultBlockState(), 18);
			else if (l.getBlockState(top).isSolidRender() && l.getBlockState(top.above()).isAir() && luck(x, 6, z, 6) == 0 && wet(top)) for (int y = 1; y <= 2 + luck(x, 8, z, 2); y++) l.setBlock(top.above(y), Blocks.SUGAR_CANE.defaultBlockState(), 18);
		}
	}
	private boolean wet(BlockPos p) { for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (l.getBlockState(p.relative(d)).is(Blocks.WATER)) return true; return false; }
	private static double shore(int x, int z, int cx, int cz, int rx, int rz) { double dx = (x - cx) / (double) rx, dz = (z - cz) / (double) rz, a = Math.atan2(dz, dx); return Math.sqrt(dx * dx + dz * dz) + .07 * Math.sin(a * 5 + 1) + .05 * Math.sin(a * 11); }
	private void loaded(int x0, int z0, int x1, int z1) { for (int cx = o.getX() + x0 >> 4; cx <= o.getX() + x1 >> 4; cx++) for (int cz = o.getZ() + z0 >> 4; cz <= o.getZ() + z1 >> 4; cz++) l.getChunk(cx, cz); }

	/** The ground of one place from now on ends at want. */
	private void column(int x, int z, int was, int want, boolean shore) {
		int sea = l.getSeaLevel() - 1, wx = o.getX() + x, wz = o.getZ() + z;
		for (int y = Math.max(was, want) + 45; y >= want; y--) {
			BlockPos b = new BlockPos(wx, y, wz);
			BlockState now = l.getBlockState(b), then = y <= sea ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
			if (now != then) l.setBlock(b, then, 18);
		}
		boolean sand = shore && want - 1 <= sea + (luck(wx, 0, wz, 3) == 0 ? 1 : 0);
		for (int y = want - 1; y > want - 6; y--) {
			BlockPos b = new BlockPos(wx, y, wz);
			if (y == want - 1) l.setBlock(b, sand ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState(), 18);
			else if (y == want - 2 || !l.getBlockState(b).isSolidRender()) l.setBlock(b, sand ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 18);
		}
	}
	/** Leaves without a trunk near them. */
	private void prune(int x, int z) {
		int wx = o.getX() + x, wz = o.getZ() + z;
		for (int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz), low = ground(l, wx, wz); y >= low; y--) {
			BlockPos b = new BlockPos(wx, y, wz);
			if (!l.getBlockState(b).is(BlockTags.LEAVES)) continue;
			boolean held = false;
			for (BlockPos p : BlockPos.betweenClosed(b.offset(-4, -3, -4), b.offset(4, 3, 4))) if (l.getBlockState(p).is(BlockTags.LOGS)) { held = true; break; }
			if (!held) l.setBlock(b, Blocks.AIR.defaultBlockState(), 18);
		}
	}
	private double far(int x, int z, int x0, int z0, int x1, int z1) {
		double dx = Math.max(Math.max(x0 - x, x - x1), 0), dz = Math.max(Math.max(z0 - z, z - z1), 0), d = Math.hypot(dx, dz);
		return d == 0 ? 0 : Math.max(.01, d + 1.6 * Math.sin((o.getX() + x) * .37) + 1.6 * Math.cos((o.getZ() + z) * .29));
	}

	/** Grass and flowers, where the ground is still free. One of n places gets something. */
	void meadow(int x0, int z0, int x1, int z1, int n, String what) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			BlockPos p = pos(x, 0, z);
			int y = ground(l, p.getX(), p.getZ());
			BlockPos at = new BlockPos(p.getX(), y, p.getZ());
			if (luck(p.getX(), 7, p.getZ(), n) != 0 || !l.getBlockState(at).isAir() || !l.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) continue;
			String[] all = SPLIT.computeIfAbsent(what, w -> w.split("\\|"));
			l.setBlock(at, state(all[luck(p.getX(), 3, p.getZ(), all.length)]), 18);
		}
	}

	/** A tree with a round crown. */
	void tree(int x, int z, int high, double wide, String log, String leaves) {
		fill(x, 0, z, x, high, z, log);
		int[][] arms = { { 1, 0 }, { -1, 1 }, { 0, -1 } };
		for (int[] a : arms) for (int i = 1; i <= wide - 1; i++) put(x + a[0] * i, high - 2 + i, z + a[1] * i, log);
		int w = (int) Math.ceil(wide);
		for (int dx = -w; dx <= w; dx++) for (int dy = -w; dy <= w; dy++) for (int dz = -w; dz <= w; dz++) {
			double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.2) / wide + luck(x + dx, high + dy, z + dz, 100) / 380.0;
			BlockPos p = pos(x + dx, high + 1 + dy, z + dz);
			if (d < 1.05 && l.getBlockState(p).isAir()) put(x + dx, high + 1 + dy, z + dz, leaves + "[persistent=true]");
		}
	}

	static List<String> dyes() { return List.of("red", "yellow", "light_blue", "lime", "orange", "pink", "white", "purple"); }
}
