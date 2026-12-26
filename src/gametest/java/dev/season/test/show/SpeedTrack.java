package dev.season.test.show;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** An ice track for boats, once around: a smooth line through some points, dug into the land, on piers over valleys and through a tunnel where a hill is in the way. */
final class SpeedTrack {
	/** From the middle to the kerb. */
	static final double HALF = 5.2;
	private static final double STEP = .5;

	/** Close points along the middle, all as high as the ice one drives on. */
	private final List<Vec3> line = new ArrayList<>();
	final double length;
	final int y;

	/** @param y the first free block above the ice @param points x and z of places it goes through, in the direction of the race */
	SpeedTrack(int y, double[][] points) {
		this.y = y;
		List<Vec3> raw = new ArrayList<>();
		int n = points.length;
		for (int i = 0; i < n; i++) for (int k = 0; k < 40; k++) {
			double[] a = points[(i + n - 1) % n], b = points[i], c = points[(i + 1) % n], d = points[(i + 2) % n];
			double u = k / 40.0;
			raw.add(new Vec3(spline(a[0], b[0], c[0], d[0], u), y, spline(a[1], b[1], c[1], d[1], u)));
		}
		raw.add(raw.getFirst());
		double left = 0, all = 0;
		for (int i = 1; i < raw.size(); i++) {
			Vec3 a = raw.get(i - 1), b = raw.get(i);
			double far = a.distanceTo(b);
			for (double s = left; s < far; s += STEP) line.add(a.lerp(b, s / far));
			all += far;
			left = Math.ceil((far - left) / STEP - 1e-9) * STEP + left - far;
		}
		length = line.size() * STEP;
	}
	private static double spline(double a, double b, double c, double d, double u) { return .5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u); }

	private Vec3 mid(double s) { double i = ((s / STEP) % line.size() + line.size()) % line.size(); int k = (int) i; return line.get(k).lerp(line.get((k + 1) % line.size()), i - k); }
	/** Which way it goes there. */
	Vec3 way(double s) { return mid(s + 1.5).subtract(mid(s - 1.5)).normalize(); }
	/** A place on the track; side is to the right of the direction of the race. */
	Vec3 at(double s, double side) { Vec3 w = way(s); return mid(s).add(-w.z * side, 0, w.x * side); }
	float yaw(double s) { Vec3 w = way(s); return (float) Math.toDegrees(Math.atan2(-w.x, w.z)); }
	/** How much it turns per block, in degrees; plus is to the right. */
	double turn(double s) { return net.minecraft.util.Mth.wrapDegrees(yaw(s + 4) - yaw(s - 4)) / 8; }
	/** The nearest place along the line. */
	double along(double x, double z) { int best = 0; double far = 1e18; for (int i = 0; i < line.size(); i++) { Vec3 p = line.get(i); double d = (p.x - x) * (p.x - x) + (p.z - z) * (p.z - z); if (d < far) { far = d; best = i; } } return best * STEP; }

	private static boolean land(BlockState s) { return !s.isAir() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.canBeReplaced() && s.getFluidState().isEmpty(); }
	private static void set(ServerLevel l, BlockPos p, Block b) { set(l, p, b.defaultBlockState()); }
	private static void set(ServerLevel l, BlockPos p, BlockState s) { if (l.getBlockState(p) != s) l.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }

	void build(ServerLevel l) {
		Random r = new Random(9);
		double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
		for (Vec3 p : line) { x0 = Math.min(x0, p.x); x1 = Math.max(x1, p.x); z0 = Math.min(z0, p.z); z1 = Math.max(z1, p.z); }
		int soft = 9;
		for (int x = (int) x0 - 22; x <= x1 + 22; x++) for (int z = (int) z0 - 22; z <= z1 + 22; z++) {
			double s = along(x + .5, z + .5), d = Math.hypot(mid(s).x - x - .5, mid(s).z - z - .5);
			if (d > HALF + 2 + soft) continue;
			l.getChunk(x >> 4, z >> 4);
			int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos c = new BlockPos(x, 0, z);
			while (top > l.getMinY() && !land(l.getBlockState(c.atY(top - 1)))) top--;
			if (d <= HALF + 2) way(l, r, c, s, d, top); else beside(l, c, d - HALF - 2, soft, top);
		}
	}

	private static final int ROOF = 7;
	private void way(ServerLevel l, Random r, BlockPos c, double s, double d, int top) {
		boolean kerb = d > HALF - .1 && d <= HALF + .95, wall = d > HALF + .95;
		// Free above, up to the roof if a hill lies over it.
		int free = top > y + ROOF + 2 ? ROOF - (int) Math.round(Math.pow(d / (HALF + 1.5), 3) * 3.5) : Math.max(ROOF + 20, top - y + 25);
		for (int h = 0; h < free; h++) if (!l.getBlockState(c.atY(y + h)).isAir()) set(l, c.atY(y + h), Blocks.AIR);
		if (top > y + ROOF + 2) for (int h = free; h < free + 2; h++) set(l, c.atY(y + h), r.nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
		boolean red = ((int) Math.floor(s / 3)) % 2 == 0;
		set(l, c.atY(y - 1), kerb ? red ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE : wall ? Blocks.SNOW_BLOCK : ice(r, s, d));
		if (wall) set(l, c.atY(y), red ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
		// Solid down to the ground; over a valley only a deck with piers.
		boolean pier = top < y - 5 && s % 14 > 3;
		for (int h = y - 2; h >= (pier ? y - 3 : Math.min(top, y - 2)); h--) set(l, c.atY(h), h == y - 2 ? Blocks.PACKED_ICE : wall || kerb ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE);
	}
	private static Block ice(Random r, double s, double d) { return d < .6 && s % 10 < 5 ? Blocks.LIGHT_BLUE_CONCRETE : r.nextInt(7) == 0 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE; }

	/** The land beside it comes up or down to the track little by little. */
	private void beside(ServerLevel l, BlockPos c, double far, int soft, int top) {
		if (top < y - 5 || top > y + ROOF + 2 && far > 1.5) return;
		int want = (int) Math.round(y + (top - y) * Math.min(1, far / soft));
		BlockState skin = l.getBlockState(c.atY(top - 1));
		if (top > y + ROOF + 2) return;
		for (int h = Math.max(top, want) + 24; h >= want; h--) if (!l.getBlockState(c.atY(h)).isAir()) set(l, c.atY(h), Blocks.AIR);
		for (int h = top - 1; h < want - 1; h++) set(l, c.atY(h), Blocks.SNOW_BLOCK);
		set(l, c.atY(want - 1), skin.is(BlockTags.ICE) ? Blocks.SNOW_BLOCK.defaultBlockState() : skin.is(Blocks.GRASS_BLOCK) ? Blocks.SNOW_BLOCK.defaultBlockState() : skin);
	}

	// ---- things on it

	/** A gate over the whole way. Two pillars, a beam, and whatever hangs there. */
	void gate(ServerLevel l, double s, Block pillar, Block a, Block b, Block cap, int high) {
		Vec3 w = way(s);
		boolean alongX = Math.abs(w.x) > Math.abs(w.z);
		BlockPos m = BlockPos.containing(at(s, 0));
		int wide = (int) Math.ceil((HALF + 1.6) / Math.max(Math.abs(w.x), Math.abs(w.z)));
		for (int i = -wide; i <= wide; i++) {
			BlockPos p = alongX ? m.offset(0, 0, i) : m.offset(i, 0, 0);
			if (Math.abs(i) == wide) { for (int h = -1; h < high + 2; h++) set(l, p.above(h), pillar); set(l, p.above(high + 2), cap); set(l, p.above(high + 3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false)); continue; }
			for (int h = high; h < high + 2; h++) set(l, p.above(h), (i + h & 1) == 0 ? a : b);
		}
	}

	/** Things beside the way, one every few blocks. side as in at(): plus is to the right. */
	void row(ServerLevel l, double from, double to, double every, double side, java.util.function.BiConsumer<BlockPos, Integer> put) {
		int n = 0;
		for (double s = from; s < to; s += every) { Vec3 p = at(s, side); int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z); put.accept(new BlockPos(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z), n++); }
	}

	/** Ribs of ice with lamps in them, close to each other: a tunnel one can look through. */
	void ribs(ServerLevel l, double from, double to) {
		for (double s = from; s < to; s += .5) {
			int n = (int) Math.floor((s - from) / 4);
			boolean rib = (s - from) % 4 < 2;
			for (double a = 0; a <= Math.PI; a += .06) {
				double side = Math.cos(a) * (HALF + 1.9), h = Math.sin(a) * 7.4;
				BlockPos p = BlockPos.containing(at(s, side)).atY(y + (int) Math.round(h));
				boolean lamp = rib && n % 2 == 0 && Math.abs(a - Math.PI / 2) > .55 && Math.abs(a - Math.PI / 2) < .68;
				if (rib) set(l, p, lamp ? Blocks.SEA_LANTERN : (n & 1) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE); else if (Math.abs(a - Math.PI / 2) < .5) set(l, p, Blocks.LIGHT_BLUE_STAINED_GLASS);
			}
		}
	}
}
