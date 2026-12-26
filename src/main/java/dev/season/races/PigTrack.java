package dev.season.races;

/**
 * The race track for pigs: two long straights and two bends around an island, seen from above with (0, 0) in the middle. The start is in the middle of the straight at negative z, and it goes towards positive x there.
 * Everything is worked out from the distance to a line in the middle of the island, so there is no list of blocks.
 */
final class PigTrack {
	enum Tile { /** Nothing. */ OUT, /** The grass in the middle and around. */ ISLAND, FENCE, SAND, /** The line at the start. */ LINE, /** Makes a pig fast. */ BOOST, /** Makes it slow. */ MUD, /** Two bales on top of each other: go around them. */ HAY }

	/** Half of a straight, and how far the inner and the outer fence are from the middle line. */
	static final int HALF = 22, IN = 4, OUT = 13;
	/** The middle of the way. */
	private static final double MID = (IN + OUT) / 2.0;
	static final double BEND = Math.PI * MID, LAP = 4 * HALF + 2 * BEND;
	static final int LAPS = 3;

	private PigTrack() {}

	/** Blocks from the middle line of the island. */
	static double away(double x, double z) { return Math.hypot(Math.max(0, Math.abs(x) - HALF), z); }

	/** How far along the lap this is, 0 at the start line and growing in the right direction, smaller than {@link #LAP}. */
	static double along(double x, double z) {
		double s;
		if (x >= HALF) s = HALF + MID * (Math.atan2(z, x - HALF) + Math.PI / 2);
		else if (x <= -HALF) s = HALF + BEND + 2 * HALF + MID * (Math.atan2(-z, -HALF - x) + Math.PI / 2);
		else if (z < 0) s = x;
		else s = HALF + BEND + HALF - x;
		return s < 0 ? s + LAP : s % LAP;
	}

	/** The place this far along the lap, as {x, z}. {@code side} blocks from the middle of the way, minus is nearer to the island. The other way round of {@link #along}. */
	static double[] point(double s, double side) {
		double r = MID + side, t = ((s % LAP) + LAP) % LAP;
		if (t < HALF) return new double[] { t, -r };
		if (t < HALF + BEND) { double a = (t - HALF) / MID - Math.PI / 2; return new double[] { HALF + Math.cos(a) * r, Math.sin(a) * r }; }
		if (t < 3 * HALF + BEND) return new double[] { HALF - (t - HALF - BEND), r };
		if (t < LAP - HALF) { double a = (t - 3 * HALF - BEND) / MID - Math.PI / 2; return new double[] { -HALF - Math.cos(a) * r, -Math.sin(a) * r }; }
		return new double[] { t - LAP, -r };
	}

	/** Which way a pig looks that runs in the right direction here, in degrees as Minecraft counts them. */
	static float yaw(double s) {
		double[] a = point(s - .5, 0), b = point(s + .5, 0);
		return (float) Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[1] - a[1]));
	}

	/** From one place on the lap to another, the short way around; negative = backwards. This is how laps are counted: whoever turns around loses what they had. */
	static double step(double from, double to) {
		double d = (to - from) % LAP;
		return d > LAP / 2 ? d - LAP : d < -LAP / 2 ? d + LAP : d;
	}

	/** Whether pigs run here. */
	private static boolean way(int x, int z) { double d = away(x, z); return d > IN + 0.5 && d <= OUT - 0.5; }

	/** What lies at this block. */
	static Tile at(int x, int z) {
		double d = away(x, z);
		if (!way(x, z)) {
			// Every block that touches the way, also over a corner: so the fence has no gaps in the bends.
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (way(x + dx, z + dz)) return Tile.FENCE;
			return d > OUT + 3.5 ? Tile.OUT : Tile.ISLAND;
		}
		double s = along(x, z), side = d - MID;
		if (x == 0 && z < 0) return Tile.LINE;
		// Something to do every few blocks, on alternating sides, always with a way around.
		if (row(s, 34) && Math.abs(side - 2) <= 1 || row(s, 74) && Math.abs(side + 2) <= 1 || row(s, 105) && Math.abs(side) <= 1 || row(s, LAP - 12) && Math.abs(side + 2.5) <= 1) return Tile.BOOST;
		if (row(s, 50) && Math.abs(side + 1.5) <= 1.5 || row(s, 90) && Math.abs(side - 1.5) <= 1.5) return Tile.MUD;
		if (hay(x, z)) return Tile.HAY;
		return Tile.SAND;
	}

	private static boolean row(double s, double where) { return Math.abs(s - where) <= 1.6; }

	/** On the back straight, one near each fence, and one right after the first bend. */
	private static boolean hay(int x, int z) { return (x == 13 || x == 12) && z == 6 || (x == 2 || x == 1) && z == 10 || (x == -10 || x == -11) && z == 7 || x == 16 && (z == -6 || z == -7); }
}
