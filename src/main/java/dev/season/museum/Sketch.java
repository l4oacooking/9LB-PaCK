package dev.season.museum;

import dev.season.museum.Land.Ground;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Draws a {@link Land} the way an old captain would: brown ink and thin watercolour on worn paper, little trees, houses and mountains, and a red X. Everybody who opens the same map sees the same picture.
 * Without Minecraft, so that it can be tested and looked at as a file.
 */
public final class Sketch {
	/** The picture is this wide and high; the land is in the middle, two pixels for each of its squares. */
	public static final int SIZE = 192, EDGE = 16, INNER = SIZE - 2 * EDGE;
	private static final int INK = 0x4a2e18, RED = 0xa8261a, PAPER = 0xdcc590;

	/** @param x the square of the treasure, with fractions @param town whether a dotted way leads from the town to the X @param townX where the town is, in squares; may be far outside */
	public record Mark(double x, double y, boolean town, double townX, double townY) {}

	private final Land land;
	private final Mark mark;
	private final long seed;
	private final Random dice;
	private final float[] r = new float[SIZE * SIZE], g = new float[SIZE * SIZE], b = new float[SIZE * SIZE];
	private final boolean[] water = new boolean[SIZE * SIZE];
	/** Pixels to the nearest coast. */
	private final float[] coast = new float[SIZE * SIZE];
	private final float[][] high = new float[Land.SIZE][Land.SIZE];
	/** Where something is drawn already: x, y and how much room it needs. */
	private final List<float[]> taken = new ArrayList<>();

	private Sketch(Land land, Mark mark, long seed) { this.land = land; this.mark = mark; this.seed = seed; dice = new Random(seed * 0x9e3779b97f4a7c15L); }

	/** The picture as 0xAARRGGBB, line after line. */
	public static int[] draw(Land land, Mark mark, long seed) {
		Sketch s = new Sketch(land, mark, seed);
		s.paper();
		s.wash();
		s.coasts();
		s.heights();
		s.things();
		s.frame();
		s.rose();
		s.way();
		s.cross();
		return s.worn();
	}

	// ---- brushes ----

	private static double hash(long s, int x, int y) { long h = s * 0x9e3779b97f4a7c15L + x * 0x632be59bd9b4e019L + y * 0xd1b54a32d192ed03L; h = (h ^ h >>> 32) * 0xd6e8feb86659fd93L; h ^= h >>> 32; return (h & 0xffffff) / (double) 0x1000000; }
	/** Soft noise from 0 to 1 with blotches of about this size. */
	private double noise(int layer, double x, double y, double size) { return noise(seed * 31 + layer, x, y, size); }
	private static double noise(long s, double x, double y, double size) {
		x /= size; y /= size;
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
		double fx = x - ix, fy = y - iy;
		fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
		return (hash(s, ix, iy) * (1 - fx) + hash(s, ix + 1, iy) * fx) * (1 - fy) + (hash(s, ix, iy + 1) * (1 - fx) + hash(s, ix + 1, iy + 1) * fx) * fy;
	}

	private void ink(int x, int y, int color, double strength) {
		if (x < 0 || y < 0 || x >= SIZE || y >= SIZE || strength <= 0) return;
		int i = y * SIZE + x;
		float a = (float) Math.min(1, strength);
		r[i] += ((color >> 16 & 255) - r[i]) * a;
		g[i] += ((color >> 8 & 255) - g[i]) * a;
		b[i] += ((color & 255) - b[i]) * a;
	}
	/** Ink of a pen: never quite even. */
	private void pen(int x, int y, double strength) { ink(x, y, INK, strength * (.8 + .35 * hash(seed + 5, x, y))); }
	private void line(double x0, double y0, double x1, double y1, int color, double strength) {
		int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
		for (int i = 0; i <= n; i++) ink((int) Math.round(x0 + (x1 - x0) * i / Math.max(1, n)), (int) Math.round(y0 + (y1 - y0) * i / Math.max(1, n)), color, strength);
	}
	/** A little picture: one letter for each pixel, a dot for nothing. @param x its middle @param y the row below its last one */
	private void stamp(int x, int y, String rows, java.util.function.IntUnaryOperator color) {
		String[] row = rows.split("/");
		for (int j = 0; j < row.length; j++) for (int i = 0; i < row[j].length(); i++) {
			char c = row[j].charAt(i);
			if (c != '.') ink(x - row[j].length() / 2 + i, y - row.length + j, color.applyAsInt(c), c == 'i' ? .85 : c == 'l' ? .5 : .9);
		}
	}

	private static boolean inside(int x, int y) { return x >= EDGE && y >= EDGE && x < SIZE - EDGE && y < SIZE - EDGE; }
	private static double square(int pixel) { return (pixel - EDGE) / 2.0; }
	private static double pixel(double square) { return EDGE + square * 2; }
	private Ground at(int x, int y) { return land.ground((int) Math.floor(square(x)), (int) Math.floor(square(y))); }
	private float high(double x, double y) {
		x = Math.clamp(x - .5, 0, Land.SIZE - 1.001); y = Math.clamp(y - .5, 0, Land.SIZE - 1.001);
		int ix = (int) x, iy = (int) y;
		float fx = (float) x - ix, fy = (float) y - iy;
		return (high[iy][ix] * (1 - fx) + high[iy][ix + 1] * fx) * (1 - fy) + (high[iy + 1][ix] * (1 - fx) + high[iy + 1][ix + 1] * fx) * fy;
	}

	// ---- the paper ----

	private void paper() {
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			int i = y * SIZE + x;
			double t = (noise(1, x, y, 46) - .5) * 26 + (noise(2, x, y, 15) - .5) * 14 + (noise(3, x * .35, y * 2.4, 3) - .5) * 7;
			r[i] = (float) ((PAPER >> 16 & 255) + t);
			g[i] = (float) ((PAPER >> 8 & 255) + t);
			b[i] = (float) ((PAPER & 255) + t * .8);
		}
		// Somebody put a wet cup on it.
		double cx = 40 + dice.nextInt(112), cy = 40 + dice.nextInt(112), size = 17 + dice.nextInt(8);
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			double d = Math.abs(Math.hypot(x - cx, y - cy) - size - noise(4, x, y, 9) * 2);
			if (d < 1.8) ink(x, y, 0x9a6a34, (1.8 - d) * .16 * noise(6, x, y, 14));
		}
	}

	// ---- land and sea ----

	private static int wash(Ground g) {
		return switch (g) {
			case WATER -> 0x9db8ad; case DEEP -> 0x84a39d; case ICE -> 0xc9d8d2; case TREE -> 0xa5ab66; case PINE -> 0x8f9c68; case SAND, CACTUS -> 0xe9d49a; case SNOW -> 0xeee8d8;
			case ROCK -> 0xb8a07c; case MARSH -> 0x979c62; case FIELD -> 0xd3b355; case LAVA -> 0xc05a2c; case GRASS -> 0xc2bd7c; case PATH, HOUSE -> 0xcfb27d; case UNKNOWN -> PAPER;
		};
	}

	private void wash() {
		for (int y = EDGE; y < SIZE - EDGE; y++) for (int x = EDGE; x < SIZE - EDGE; x++) {
			// Not along the squares but a little beside them, as a hand would paint it.
			double sx = square(x) - .5 + (noise(10, x, y, 5) - .5) * 1.3, sy = square(y) - .5 + (noise(11, x, y, 5) - .5) * 1.3;
			int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy);
			double fx = sx - ix, fy = sy - iy, wet = 0, cr = 0, cg = 0, cb = 0, known = 0;
			for (int k = 0; k < 4; k++) {
				double part = ((k & 1) == 0 ? 1 - fx : fx) * ((k & 2) == 0 ? 1 - fy : fy);
				Ground at = land.ground(ix + (k & 1), iy + (k >> 1));
				int c = wash(at);
				cr += part * (c >> 16 & 255); cg += part * (c >> 8 & 255); cb += part * (c & 255);
				if (at.wet()) wet += part;
				if (at != Ground.UNKNOWN) known += part;
			}
			water[y * SIZE + x] = wet > .5;
			ink(x, y, (int) cr << 16 | (int) cg << 8 | (int) cb, known * (.52 + .3 * noise(12, x, y, 11)));
		}
	}

	private void coasts() {
		// How far it is to the other side, in two sweeps over the picture.
		for (int i = 0; i < coast.length; i++) { int x = i % SIZE, y = i / SIZE; coast[i] = 99; if (inside(x, y)) for (int[] n : new int[][] { { 1, 0 }, { 0, 1 }, { -1, 0 }, { 0, -1 } }) if (inside(x + n[0], y + n[1]) && water[i] != water[(y + n[1]) * SIZE + x + n[0]]) coast[i] = .5f; }
		for (int pass = 0; pass < 2; pass++) for (int k = 0; k < coast.length; k++) {
			int i = pass == 0 ? k : coast.length - 1 - k, x = i % SIZE, y = i / SIZE, s = pass == 0 ? -1 : 1;
			for (int[] n : new int[][] { { s, 0, 0 }, { 0, s, 0 }, { s, s, 1 }, { -s, s, 1 } }) if (x + n[0] >= 0 && x + n[0] < SIZE && y + n[1] >= 0 && y + n[1] < SIZE) coast[i] = Math.min(coast[i], coast[(y + n[1]) * SIZE + x + n[0]] + (n[2] == 0 ? 1 : 1.41f));
		}
		for (int y = EDGE; y < SIZE - EDGE; y++) for (int x = EDGE; x < SIZE - EDGE; x++) {
			int i = y * SIZE + x;
			float d = coast[i];
			if (!water[i]) { if (d < 1) pen(x, y, .82); continue; }
			// The paint is thicker at the shore, and thin lines follow it.
			if (d < 7) ink(x, y, 0x5f8580, (7 - d) * .05);
			if (d >= 3 && d < 4) pen(x, y, .26);
			if (d >= 6 && d < 7 && noise(13, x, y, 7) > .42) pen(x, y, .16);
		}
	}

	private void heights() {
		int n = Land.SIZE;
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) high[y][x] = land.height(x, y);
		// Trees and houses are no hills.
		for (int pass = 0; pass < 3; pass++) {
			float[][] old = new float[n][];
			for (int y = 0; y < n; y++) old[y] = high[y].clone();
			for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) { float sum = 0; for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) sum += old[Math.clamp(y + j, 0, n - 1)][Math.clamp(x + i, 0, n - 1)]; high[y][x] = sum / 9; }
		}
		for (int y = EDGE; y < SIZE - EDGE; y++) for (int x = EDGE; x < SIZE - EDGE; x++) {
			if (water[y * SIZE + x] || at(x, y) == Ground.UNKNOWN) continue;
			float h = high(square(x), square(y)), right = high(square(x + 1), square(y)), below = high(square(x), square(y + 1));
			// Light from the upper left.
			double slope = (right - h) + (below - h);
			if (slope < 0) ink(x, y, 0x6e4d2a, Math.min(.3, -slope * .13)); else ink(x, y, 0xfbf0cc, Math.min(.3, slope * .11));
			if ((int) (h / 9) != (int) (right / 9) || (int) (h / 9) != (int) (below / 9)) pen(x, y, .3);
		}
	}

	// ---- little pictures ----

	private boolean free(double x, double y, double room) {
		if (x < EDGE + room * .7 || y < EDGE + room || x > SIZE - EDGE - room * .7 || y > SIZE - EDGE - 1) return false;
		if (Math.hypot(x - pixel(mark.x), y - pixel(mark.y)) < room + 8) return false;
		for (float[] t : taken) if (Math.hypot(x - t[0], y - t[1]) < Math.max(room, t[2]) * .9 + Math.min(room, t[2]) * .25) return false;
		return true;
	}

	private record Thing(int x, int y, Runnable draw) {}

	private interface Place { Runnable at(int x, int y); }
	/** Tries places all over the land, in a loose grid of this width. */
	private void scatter(List<Thing> out, int step, double room, Place place) {
		for (int gy = EDGE; gy < SIZE - EDGE; gy += step) for (int gx = EDGE; gx < SIZE - EDGE; gx += step) {
			int x = gx + dice.nextInt(step), y = gy + dice.nextInt(step);
			if (!inside(x, y)) continue;
			Runnable draw = place.at(x, y);
			if (draw == null || !free(x, y, room)) continue;
			taken.add(new float[] { x, y, (float) room });
			out.add(new Thing(x, y, draw));
		}
	}

	/** How many of the squares around a pixel are this, 0 to 1. */
	private double share(int x, int y, int reach, Ground... which) {
		int n = 0, all = 0, sx = (int) square(x), sy = (int) square(y);
		for (int j = -reach; j <= reach; j++) for (int i = -reach; i <= reach; i++) { all++; Ground g = land.ground(sx + i, sy + j); for (Ground w : which) if (g == w) n++; }
		return n / (double) all;
	}
	private float relief(int x, int y, int reach) {
		float lo = 999, hi = 0;
		for (int j = -reach; j <= reach; j += 2) for (int i = -reach; i <= reach; i += 2) { float h = high(square(x) + i, square(y) + j); lo = Math.min(lo, h); hi = Math.max(hi, h); }
		return hi - lo;
	}

	private void things() {
		List<Thing> all = new ArrayList<>();
		// The largest things first, so that they get their room.
		ship();
		scatter(all, 9, 8, (x, y) -> share(x, y, 1, Ground.HOUSE) >= .3 && !water[y * SIZE + x] ? () -> house(x, y) : null);
		scatter(all, 13, 13, (x, y) -> {
			if (water[y * SIZE + x] || at(x, y) == Ground.UNKNOWN) return null;
			float relief = relief(x, y, 6), above = high(square(x), square(y));
			return relief > 24 && above > 22 && share(x, y, 2, Ground.WATER, Ground.DEEP, Ground.HOUSE) < .1 ? () -> mountain(x, y, Math.min(9, 5 + (int) (relief / 14)), share(x, y, 3, Ground.SNOW, Ground.ICE) > .4) : null;
		});
		scatter(all, 6, 5.4, (x, y) -> share(x, y, 1, Ground.TREE, Ground.PINE) > .45 && !water[y * SIZE + x] ? share(x, y, 2, Ground.PINE) > share(x, y, 2, Ground.TREE) ? () -> pine(x, y) : () -> tree(x, y) : null);
		scatter(all, 9, 7, (x, y) -> share(x, y, 2, Ground.CACTUS) > .03 && !water[y * SIZE + x] ? () -> stamp(x, y, "..i../i.i../i.i.i/iii.i/..iii/..i../..i..", c -> 0x4f5a2c) : null);
		scatter(all, 9, 7, (x, y) -> at(x, y) == Ground.MARSH ? () -> stamp(x, y, "i...i/i.i.i/.iii.", c -> 0x4c5430) : null);
		scatter(all, 14, 11, (x, y) -> { float relief = relief(x, y, 4); return !water[y * SIZE + x] && relief > 11 && at(x, y) != Ground.UNKNOWN ? () -> hill(x, y, relief > 17 ? 5 : 4) : null; });
		scatter(all, 13, 10, (x, y) -> water[y * SIZE + x] && coast[y * SIZE + x] > 7 ? () -> { for (int i = -4; i <= 4; i++) pen(x + i, y + new int[] { 0, -1, -1, 0, 1, 1, 0, -1, -1 }[i + 4], .42); } : null);
		scatter(all, 5, 3, (x, y) -> (at(x, y) == Ground.SAND || at(x, y) == Ground.CACTUS) && !water[y * SIZE + x] && coast[y * SIZE + x] > 2 ? () -> { pen(x, y, .4); if (hash(seed, x, y) > .6) pen(x + 2, y + 1, .3); } : null);
		for (int y = EDGE; y < SIZE - EDGE; y++) for (int x = EDGE; x < SIZE - EDGE; x++) {
			Ground g = at(x, y);
			if (g == Ground.FIELD && Math.floorMod(x + y, 4) == 0) pen(x, y, .42);
			if (g == Ground.PATH && (x >> 1) % 2 == (y >> 1) % 2) ink(x, y, 0x8a6134, .5);
			if (g == Ground.LAVA && hash(seed + 9, x, y) > .75) ink(x, y, 0x7c2612, .5);
		}
		// What is nearer to us stands in front.
		all.sort(Comparator.comparingInt(Thing::y));
		all.forEach(t -> t.draw.run());
	}

	private void tree(int x, int y) {
		boolean big = hash(seed + 1, x, y) > .45;
		int leaf = hash(seed + 2, x, y) > .5 ? 0x8d9a4e : 0x7f8f4a;
		stamp(x, y, big ? ".iii./iaabi/iabbi/iabbi/.iii./..i.." : ".ii./iabi/iabi/.ii./.i..", c -> c == 'i' ? INK : c == 'a' ? 0xa9b163 : leaf);
	}
	private void pine(int x, int y) {
		boolean big = hash(seed + 1, x, y) > .5;
		stamp(x, y, big ? "..i../.iai./.iai./iabbi/.iai./iabbi/iiiii/..i.." : "..i../.iai./iabbi/iiiii/..i..", c -> c == 'i' ? INK : c == 'a' ? 0x8f9c62 : 0x6d7d49);
	}
	private void house(int x, int y) {
		int roof = hash(seed + 3, x, y) > .5 ? 0xa9532f : 0x96603a;
		stamp(x, y, "..iii..../.iaaai.../iaaaaai../iiiiiiii./.ipppipi./.ipkpipi./.iiiiiii.", c -> c == 'i' ? INK : c == 'a' ? roof : c == 'k' ? 0x5d3a20 : 0xead9ac);
	}
	private void hill(int x, int y, int w) {
		for (int i = -w; i <= w; i++) { int h = (int) Math.round(Math.sqrt(1 - i * i / (double) (w * w + 1)) * w * .75); pen(x + i, y - h, i < 0 ? .4 : .62); }
		for (int k = 0; k < 3; k++) line(x + w - 3 - k, y - w * .45 + k, x + w - 2 - k, y - w * .2 + k, INK, .3);
	}
	private void mountain(int x, int y, int h, boolean snow) {
		// Behind it nothing is seen.
		for (int j = 0; j <= h + 1; j++) { int w = (int) Math.round(j * .95); for (int i = -w; i <= w; i++) ink(x + i, y - h - 1 + j, i > j * .15 ? 0xa88a62 : 0xe2cf9f, .92); }
		if (snow) for (int j = 0; j <= h / 2; j++) for (int i = -j; i <= j; i++) ink(x + i, y - h - 1 + j, i > 0 ? 0xd8d2c2 : 0xf6f1e2, .9);
		for (int j = 0; j <= h + 1; j++) {
			int w = (int) Math.round(j * .95), jag = hash(seed + 7, x, y + j) > .7 ? 1 : 0;
			pen(x - w - jag, y - h - 1 + j, .75);
			pen(x + w + jag, y - h - 1 + j, .95);
			if (j > 2 && j % 2 == 0) for (int i = 1; i < w - 1; i += 2) pen(x + i + (int) (j * .15), y - h - 1 + j, .5);
			if (j > 1) pen(x + (int) Math.round(Math.sin(j * 1.7 + x) * .8 + j * .12), y - h - 1 + j, .45);
		}
	}
	/** On wide water, far from every shore, somebody is on the way. */
	private void ship() {
		int bx = 0, by = 0;
		double best = 15;
		for (int y = EDGE + 14; y < SIZE - EDGE - 6; y++) for (int x = EDGE + 10; x < SIZE - EDGE - 10; x++) {
			double d = !water[y * SIZE + x] ? 0 : Math.min(coast[y * SIZE + x], Math.hypot(x - pixel(mark.x), y - pixel(mark.y)) - 6) + hash(seed + 4, x >> 3, y >> 3) * 4;
			if (d > best) { best = d; bx = x; by = y; }
		}
		if (bx == 0) return;
		taken.add(new float[] { bx, by - 4, 16 });
		stamp(bx, by, "......i...../.....ii.r.../....ipirrr../...ippippi../..ippipppi../..ippippppi./.ipppipppi../.iiiiiiiii../......i...../kkkkkikkkkkk/.kaaaaaaaak./..kkkkkkkk..", c -> c == 'i' || c == 'k' ? INK : c == 'r' ? RED : c == 'a' ? 0x8a5a30 : 0xf0e3bd);
		for (int i = -8; i <= 8; i++) pen(bx + i, by + (Math.floorMod(i, 4) < 2 ? 0 : 1), .5);
	}

	// ---- frame, compass, way and X ----

	private void frame() {
		int a = EDGE - 1, z = SIZE - EDGE;
		for (int i = a; i <= z; i++) { pen(i, a, .95); pen(i, z, .95); pen(a, i, .95); pen(z, i, .95); }
		for (int i = a - 5; i <= z + 5; i++) { pen(i, a - 5, .8); pen(i, z + 5, .8); pen(a - 5, i, .8); pen(z + 5, i, .8); }
		// The measuring band: black and white pieces of ten squares.
		for (int i = 0; i < INNER; i++) for (int k = 2; k <= 3; k++) if (i / 20 % 2 == 0) { pen(EDGE + i, a - k, .72); pen(EDGE + i, z + k, .72); pen(a - k, EDGE + i, .72); pen(z + k, EDGE + i, .72); }
		for (int[] c : new int[][] { { a - 3, a - 3 }, { z + 3, a - 3 }, { a - 3, z + 3 }, { z + 3, z + 3 } }) for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) ink(c[0] + i, c[1] + j, RED, i == 0 && j == 0 ? .2 : .75);
	}

	private void rose() {
		// In the corner that is farthest from the X, and not on the way there.
		int cx = 0, cy = 0;
		double best = -1;
		for (int k = 0; k < 4; k++) {
			int x = (k & 1) == 0 ? EDGE + 18 : SIZE - EDGE - 18, y = (k & 2) == 0 ? EDGE + 22 : SIZE - EDGE - 18;
			double d = Math.hypot(x - pixel(mark.x), y - pixel(mark.y));
			if (mark.town) for (double[] p : route()) d = Math.min(d, Math.hypot(x - p[0], y - p[1]) * 2);
			if (d > best) { best = d; cx = x; cy = y; }
		}
		for (int y = -18; y <= 15; y++) for (int x = -15; x <= 15; x++) { double d = Math.hypot(x, y + 1); if (d < 16) ink(cx + x, cy + y, PAPER, Math.min(.88, (16 - d) * .2)); }
		for (int k = 0; k < 360; k += 6) { double w = Math.toRadians(k); pen((int) Math.round(cx + Math.cos(w) * 9), (int) Math.round(cy + Math.sin(w) * 9), .5); }
		// Eight points, the four main ones longer, each half dark and half light.
		for (int y = -13; y <= 13; y++) for (int x = -13; x <= 13; x++) {
			int along = Math.max(Math.abs(x), Math.abs(y)), beside = Math.min(Math.abs(x), Math.abs(y));
			boolean dark = Math.abs(x) > Math.abs(y) ? x * y > 0 : x * y < 0;
			if (beside <= (13 - along) * .24) ink(cx + x, cy + y, dark || beside == 0 && along > 9 ? INK : 0xf0dfb2, .95);
			else if (along <= 7 && along - beside <= (7 - along) * .5) ink(cx + x, cy + y, dark ? 0x7c5a34 : 0xe3cd98, .85);
		}
		for (int y = 4; y <= 13; y++) for (int x = -2; x <= 2; x++) if (Math.abs(x) <= (13 - y) * .24) ink(cx + x, cy - y, x > 0 ? 0x7c1a10 : RED, .9);
		stamp(cx, cy - 13, "i...i/ii..i/i.i.i/i..ii/i...i", c -> INK);
	}

	/** Pixels of the way from the town to the X, or from the edge of the map if the town is outside. */
	private List<double[]> route() {
		double x1 = pixel(mark.x), y1 = pixel(mark.y), x0 = pixel(mark.townX), y0 = pixel(mark.townY), lo = EDGE + 7, hi = SIZE - EDGE - 7;
		// Cut where it leaves the map.
		double t = 1;
		if (x0 < lo) t = Math.min(t, (x1 - lo) / (x1 - x0));
		if (x0 > hi) t = Math.min(t, (hi - x1) / (x0 - x1));
		if (y0 < lo) t = Math.min(t, (y1 - lo) / (y1 - y0));
		if (y0 > hi) t = Math.min(t, (hi - y1) / (y0 - y1));
		// Also if the X itself is at the very edge.
		t = Math.max(0, t);
		x0 = Math.clamp(x1 + (x0 - x1) * t, lo, hi);
		y0 = Math.clamp(y1 + (y0 - y1) * t, lo, hi);
		double far = Math.hypot(x1 - x0, y1 - y0), bow = far * (hash(seed + 21, 1, 1) > .5 ? .16 : -.16), mx = (x0 + x1) / 2 - (y1 - y0) / Math.max(1, far) * bow, my = (y0 + y1) / 2 + (x1 - x0) / Math.max(1, far) * bow;
		List<double[]> way = new ArrayList<>();
		int n = (int) Math.ceil(far);
		for (int i = 0; i <= n; i++) { double u = i / (double) Math.max(1, n), v = 1 - u, wob = Math.sin(i * .21 + seed % 7) * 1.4 * Math.sin(u * Math.PI); way.add(new double[] { Math.clamp(v * v * x0 + 2 * u * v * mx + u * u * x1 + wob, lo, hi), Math.clamp(v * v * y0 + 2 * u * v * my + u * u * y1 + wob, lo, hi) }); }
		return way;
	}

	private void way() {
		if (!mark.town) return;
		List<double[]> way = route();
		for (int i = 0; i < way.size(); i++) {
			double[] p = way.get(i);
			if (Math.hypot(p[0] - pixel(mark.x), p[1] - pixel(mark.y)) < 9 || i < 8 || i % 7 >= 4) continue;
			int x = (int) Math.round(p[0]), y = (int) Math.round(p[1]);
			ink(x, y, RED, .85);
			ink(x, y + 1, 0x6e1c12, .45);
		}
		if (way.size() < 14) return;
		int x = (int) Math.round(way.getFirst()[0]), y = (int) Math.round(way.getFirst()[1]);
		for (int j = -7; j <= 6; j++) for (int i = -7; i <= 7; i++) { double d = Math.hypot(i, j); if (d < 7.5) ink(x + i, y + j, PAPER, Math.min(.8, (7.5 - d) * .3)); }
		// The town: a tower with a flag between two houses.
		stamp(x, y + 5, "....irr..../....irrr.../....i....../...iii...../...ipi.i.../.i.ipiiai../iaiipiaaai./iiiipiiiii./ipiipiipki./iiiiiiiiii.", c -> c == 'i' ? INK : c == 'r' ? RED : c == 'a' ? 0xa9532f : c == 'k' ? 0x5d3a20 : 0xead9ac);
	}

	private void cross() {
		double cx = pixel(mark.x), cy = pixel(mark.y);
		for (int y = -9; y <= 9; y++) for (int x = -9; x <= 9; x++) { double d = Math.hypot(x, y); if (d < 9) ink((int) Math.round(cx) + x, (int) Math.round(cy) + y, PAPER, Math.min(.6, (9 - d) * .13)); }
		// Two strokes with a broad brush: thick where it starts, dry where it ends.
		for (int s = 0; s < 2; s++) for (double t = -1; t <= 1; t += .04) {
			double x = cx + t * 6.2, y = cy + (s == 0 ? t : -t) * 5.8 + Math.sin(t * 2 + s) * .7, w = 1.9 - (t + 1) * .45;
			for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) if (Math.hypot(i, j) <= w && !(t > .5 && hash(seed + 30, (int) x + i, (int) y + j) > .8)) ink((int) Math.round(x) + i, (int) Math.round(y) + j, i + j > 1 ? 0x741509 : RED, .8);
		}
	}

	// ---- years in a pocket ----

	/** An empty sheet of the same paper in another size, for letters. */
	public static int[] sheet(int w, int h, long seed) {
		int[] out = new int[w * h];
		long s = seed * 31 + 900;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int e = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y));
			double torn = e + .5 - noise(s, x, y, 7) * 2.6 - (noise(s + 1, x, y, 19) > .72 ? noise(s + 2, x, y, 4) * 2.4 : 0);
			if (torn < 0) continue;
			double t = (noise(s + 3, x, y, 46) - .5) * 24 + (noise(s + 4, x, y, 15) - .5) * 13 + (noise(s + 5, x * .35, y * 2.4, 3) - .5) * 7 + (hash(s, x, y) - .5) * 8 - (torn < 1.1 ? 78 : Math.max(0, 9 - e) * 4.2);
			int middle = h / 2 + (int) Math.round(noise(s + 6, x, 0, 30) * 2);
			t += y == middle ? -17 : y == middle + 1 ? 13 : 0;
			out[y * w + x] = 0xff000000 | tone((PAPER >> 16 & 255) + t) << 16 | tone((PAPER >> 8 & 255) + t) << 8 | tone((PAPER & 255) + t * .9);
		}
		return out;
	}

	private int[] worn() {
		int[] out = new int[SIZE * SIZE];
		int burnt = dice.nextInt(4);
		double bx = (burnt & 1) == 0 ? -2 : SIZE + 2, by = (burnt & 2) == 0 ? -2 : SIZE + 2;
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			int i = y * SIZE + x, e = Math.min(Math.min(x, SIZE - 1 - x), Math.min(y, SIZE - 1 - y));
			// The edge is torn, one corner was too near to a candle.
			double torn = e + .5 - noise(40, x, y, 7) * 3.2 - (noise(41, x, y, 23) > .7 ? noise(42, x, y, 4) * 3 : 0), fire = Math.hypot(x - bx, y - by) - 11 - noise(43, x, y, 6) * 8;
			double rim = Math.min(torn, fire * .7);
			if (rim < 0) continue;
			if (rim < 1.1) ink(x, y, fire < torn ? 0x1f120a : 0x6b4822, fire < torn ? .9 : .62); else if (fire < 7) ink(x, y, 0x3b2412, (7 - fire) * .1);
			ink(x, y, 0x7a5327, Math.max(0, 14 - e) * .022 + Math.max(0, noise(44, x, y, 30) - .62) * .5);
			// Folded twice one way and once the other.
			for (int f : new int[] { SIZE / 3, SIZE * 2 / 3 }) fold(x, y, x - f - (int) Math.round(noise(45, 0, y, 30) * 2));
			fold(x, y, y - SIZE / 2 - (int) Math.round(noise(46, x, 0, 30) * 2));
			double grain = (hash(seed + 50, x, y) - .5) * 9;
			out[i] = 0xff000000 | tone(r[i] + grain) << 16 | tone(g[i] + grain) << 8 | tone(b[i] + grain);
		}
		return out;
	}
	private void fold(int x, int y, int d) { if (d == 0) ink(x, y, 0x5a3b1c, .2 + .22 * noise(47, x, y, 5)); else if (d == 1) ink(x, y, 0xfff4d2, .28); else if (d == -1 || d == -2) ink(x, y, 0x7a5327, .07); }
	private static int tone(double v) { return (int) Math.clamp(v, 0, 255); }
}
