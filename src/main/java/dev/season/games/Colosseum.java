package dev.season.games;

import java.util.HashMap;
import java.util.Map;

/**
 * The plan of the round arena for the monster waves, block by block. x and z count from the middle, y = 0 is the sand people stand on.
 * It is made of rules, so it fits any number of players: sand, a wall with lamps, four gates with a chamber behind each, seats above, and a crown with flags.
 */
public final class Colosseum {
	public enum Mat { SAND, SAND_DARK, UNDER, ROCK, WALL, WALL_OLD, WALL_FOOT, WALL_TOP, PILLAR, LAMP, BARS_X, BARS_Z, FLOOR_DARK, SEAT_NORTH, SEAT_SOUTH, SEAT_WEST, SEAT_EAST, STEP, RISER, CROWN, POLE, FLAG_A, FLAG_B, STAND, LANTERN, HUNG_LANTERN }
	public record Spot(int x, int y, int z) {}

	/** The top of the wall. Nobody jumps that high. */
	public static final int WALL = 6;
	public static final double SEAT = 2.6;
	/** Everybody begins this far from the middle: between the chest and the four pillars. */
	public static final double START = 2.9;
	private static final int ROWS = 4, CHAMBER = 4;

	public final int radius;
	private final Map<Spot, Mat> plan = new HashMap<>();

	public static int radius(int players) { return 15 + Math.min(players, 10); }

	public Colosseum(int radius) {
		this.radius = radius;
		int outer = radius + 2 + ROWS * 2 + 2;
		for (int x = -outer; x <= outer; x++) for (int z = -outer; z <= outer; z++) column(x, z, Math.hypot(x, z), outer);
		for (int side = 0; side < 4; side++) gate(side);
		// Four short pillars in the middle: light, and something to hide behind from arrows.
		for (int x : new int[] {-4, 4}) for (int z : new int[] {-4, 4}) { put(x, 1, z, Mat.STAND); put(x, 2, z, Mat.STAND); put(x, 3, z, Mat.LANTERN); }
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(x, 0, z, Mat.WALL_FOOT);
	}

	public Map<Spot, Mat> plan() { return plan; }
	private void put(int x, int y, int z, Mat m) { plan.put(new Spot(x, y, z), m); }
	private void cut(int x, int y, int z) { plan.remove(new Spot(x, y, z)); }
	/** Always the same for the same place, so that repairs do not change the look. */
	private static int noise(int x, int y, int z) { int h = x * 73428767 ^ y * 912931 ^ z * 42317861; h ^= h >>> 13; h *= 0x5bd1e995; return (h ^ h >>> 15) & 0xffff; }

	private void column(int x, int z, double d, int outer) {
		if (d > outer) return;
		double turn = Math.atan2(z, x) / (2 * Math.PI) + .5;
		if (d <= radius) {
			boolean ring = d > radius - 3 && d <= radius - 2 || d > 6.5 && d <= 7.5, spoke = d > 7 && d < radius - 2 && (Math.abs(Math.abs(x) - Math.abs(z)) == 0);
			put(x, 0, z, ring || spoke || noise(x, 0, z) % 100 < 5 ? Mat.SAND_DARK : Mat.SAND);
			put(x, -1, z, Mat.UNDER);
			put(x, -2, z, Mat.ROCK);
			return;
		}
		if (d <= radius + 2) {
			// A pillar with a lamp every 1/16 of the circle, but not in front of the gates.
			double at = turn * 16 % 1, wide = 1.1 / (2 * Math.PI * radius / 16);
			boolean pillar = Math.abs(at - .5) < wide, front = d <= radius + 1;
			put(x, -2, z, Mat.ROCK);
			for (int y = -1; y <= WALL; y++) put(x, y, z, y == WALL ? Mat.WALL_TOP : pillar && front ? y == 4 && Math.abs(at - .5) < wide * .55 ? Mat.LAMP : Mat.PILLAR : y <= 1 ? Mat.WALL_FOOT : noise(x, y, z) % 100 < 22 ? Mat.WALL_OLD : Mat.WALL);
			return;
		}
		double seat = d - radius - 2;
		int row = (int) (seat / 2);
		if (row < ROWS) {
			int y = WALL + 1 + row * 2;
			boolean front = seat - row * 2 < 1;
			// Stairs cut the seats into blocks.
			boolean aisle = Math.abs(turn * 8 % 1 - .5) < .9 / (2 * Math.PI * d / 8);
			put(x, y, z, front ? aisle ? Mat.WALL_TOP : seat(x, z) : aisle ? Mat.RISER : Mat.STEP);
			put(x, y - 1, z, Mat.RISER);
			put(x, y - 2, z, Mat.RISER);
			return;
		}
		int top = WALL + 1 + ROWS * 2 + 1;
		boolean tooth = turn * 48 % 1 < .5;
		for (int y = -2; y <= top; y++) put(x, y, z, y == top - 1 ? Mat.WALL_TOP : noise(x, y, z) % 100 < 22 ? Mat.WALL_OLD : Mat.WALL);
		if (tooth) put(x, top + 1, z, Mat.CROWN);
		if (d > outer - 1.2 && Math.abs(turn * 8 % 1 - .5) < .55 / (2 * Math.PI * d / 8)) {
			for (int y = top + 1; y <= top + 6; y++) put(x, y, z, Mat.POLE);
			Mat colour = (int) (turn * 8) % 2 == 0 ? Mat.FLAG_A : Mat.FLAG_B;
			// The flags blow along the wall.
			boolean along = Math.abs(x) > Math.abs(z);
			for (int i = 1; i <= 3; i++) for (int y = 0; y < (i == 3 ? 1 : 2); y++) put(along ? x : x + i, top + 6 - y, along ? z + i : z, colour);
		}
	}

	/** The way the back of the seat looks: away from the middle. */
	private static Mat seat(int x, int z) { return Math.abs(x) > Math.abs(z) ? x > 0 ? Mat.SEAT_EAST : Mat.SEAT_WEST : z > 0 ? Mat.SEAT_SOUTH : Mat.SEAT_NORTH; }

	/** @param out blocks away from the middle @param along blocks to the side */
	private static Spot turned(int side, int out, int y, int along) { return switch (side) { case 0 -> new Spot(out, y, along); case 1 -> new Spot(-out, y, along); case 2 -> new Spot(along, y, out); default -> new Spot(along, y, -out); }; }

	private void gate(int side) {
		int back = radius + 2 + CHAMBER + 1;
		for (int out = radius - 1; out <= back; out++) for (int along = -3; along <= 3; along++) {
			boolean passage = out <= radius + 2, side3 = Math.abs(along) == 3, hall = !passage && !side3 && out < back;
			for (int y = -1; y <= 4; y++) {
				Spot s = turned(side, out, y, along);
				if (passage) { if (Math.abs(along) <= 1 && y >= 1 && y <= 3) cut(s.x, s.y, s.z); else if (Math.abs(along) == 2 && out >= radius && y >= 1 && y <= 4 || Math.abs(along) <= 1 && y == 4 && out >= radius) put(s.x, s.y, s.z, Mat.PILLAR); else if (Math.abs(along) <= 1 && y == 0 && out > radius) put(s.x, s.y, s.z, Mat.FLOOR_DARK); }
				else if (hall && y >= 1 && y <= 3) cut(s.x, s.y, s.z);
				else put(s.x, s.y, s.z, y == 0 ? Mat.FLOOR_DARK : y == -1 ? Mat.ROCK : Mat.WALL_OLD);
			}
			if (passage && Math.abs(along) <= 1) { Spot low = turned(side, out, -1, along); put(low.x, low.y, low.z, Mat.UNDER); put(low.x, -2, low.z, Mat.ROCK); }
		}
		// A lamp and red cloth above it, so that everybody knows where they come from.
		for (int along = -2; along <= 2; along++) { Spot s = turned(side, along == 0 ? radius + 1 : radius, 5, along); put(s.x, s.y, s.z, along == 0 ? Mat.LAMP : Mat.FLAG_A); }
		for (Spot s : bars(side)) put(s.x, s.y, s.z, side < 2 ? Mat.BARS_Z : Mat.BARS_X);
		for (int along : new int[] {-2, 2}) { Spot s = turned(side, back - 1, 3, along); put(s.x, s.y, s.z, Mat.HUNG_LANTERN); }
	}

	/** The blocks of one gate. */
	public java.util.List<Spot> bars(int side) {
		java.util.List<Spot> out = new java.util.ArrayList<>();
		for (int along = -1; along <= 1; along++) for (int y = 1; y <= 3; y++) out.add(turned(side, radius + 1, y, along));
		return out;
	}

	/** Where the monsters of a gate appear; {@code n} spreads them over the chamber. */
	public Spot spawn(int side, int n) { return turned(side, radius + 4 + n / 3 % 2, 1, n % 3 - 1); }
	/** Where the {@code n}th of the fallen sits, as an angle: spread around the front row, never above a gate. They sit {@link #SEAT} blocks behind the wall. */
	public static double seat(int n) { return (n * 5 % 8 + .5 + n / 8 % 2 * .2) * Math.PI / 4; }
	/** On the sand in front of a gate. */
	public Spot inside(int side) { return turned(side, radius - 3, 1, 0); }
	/** In front of the gate, for the sound and the dust. */
	public Spot front(int side) { return turned(side, radius, 2, 0); }

	/** The part that monsters can blow up and that is mended between the waves; the gates are not in it. */
	public boolean mend(Spot s, Mat m) { return s.y <= WALL && Math.hypot(s.x, s.z) <= radius + 8 && m != Mat.BARS_X && m != Mat.BARS_Z; }

	/** Is somebody there where only monsters should be, or up on the seats? {@code x} and {@code z} from the middle of the arena. */
	public boolean outside(double x, double z) { return Math.hypot(x, z) > radius + 1.2; }
}
