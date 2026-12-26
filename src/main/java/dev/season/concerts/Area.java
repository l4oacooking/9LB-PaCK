package dev.season.concerts;

/** A box of blocks, both corners included, and how it lies after quarter turns. No Minecraft in here, so everything about places can be tested. */
public record Area(int x0, int y0, int z0, int x1, int y1, int z1) {
	/** What a truck holds: a big stage with its lights. */
	public static final int WIDE = 24, HIGH = 12;

	/** Two corners in any order. */
	public static Area of(int ax, int ay, int az, int bx, int by, int bz) {
		return new Area(Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz), Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz));
	}

	/** Where a load of this size lies when its lowest corner is here, after some quarter turns. */
	public static Area placed(int x, int y, int z, int w, int h, int d, int turns) {
		boolean across = (turns & 1) == 1;
		return new Area(x, y, z, x + (across ? d : w) - 1, y + h - 1, z + (across ? w : d) - 1);
	}

	/**
	 * The lowest corner that puts the middle of the near edge at a block, with the rest lying ahead.
	 * @param look where the player looks: 0 = south (+z), 1 = west, 2 = north, 3 = east, like Minecraft counts
	 */
	public static int[] ahead(int x, int z, int look, int w, int d, int turns) {
		boolean across = (turns & 1) == 1;
		int wide = across ? d : w, deep = across ? w : d;
		return switch (look & 3) {
			case 0 -> new int[] {x - wide / 2, z};
			case 1 -> new int[] {x - wide + 1, z - deep / 2};
			case 2 -> new int[] {x - wide / 2, z - deep + 1};
			default -> new int[] {x, z - deep / 2};
		};
	}

	/** Where a cell of a w x d load lies after quarter turns to the right, seen from above. */
	public static int turnX(int x, int z, int w, int d, int turns) { return switch (turns & 3) { case 0 -> x; case 1 -> d - 1 - z; case 2 -> w - 1 - x; default -> z; }; }
	public static int turnZ(int x, int z, int w, int d, int turns) { return switch (turns & 3) { case 0 -> z; case 1 -> x; case 2 -> d - 1 - z; default -> w - 1 - x; }; }
	/** The same for exact places, for things that hang on walls. */
	public static double turnX(double x, double z, int w, int d, int turns) { return switch (turns & 3) { case 0 -> x; case 1 -> d - z; case 2 -> w - x; default -> z; }; }
	public static double turnZ(double x, double z, int w, int d, int turns) { return switch (turns & 3) { case 0 -> z; case 1 -> x; case 2 -> d - z; default -> w - x; }; }

	public int w() { return x1 - x0 + 1; }
	public int h() { return y1 - y0 + 1; }
	public int d() { return z1 - z0 + 1; }
	/** Corners come from a player's game, so the size may be absurd: no overflow here. */
	public boolean fits() { return (long) x1 - x0 < WIDE && (long) z1 - z0 < WIDE && (long) y1 - y0 < HIGH; }
	public int volume() { return w() * h() * d(); }
	public boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }
	public boolean meets(Area o) { return x0 <= o.x1 && o.x0 <= x1 && y0 <= o.y1 && o.y0 <= y1 && z0 <= o.z1 && o.z0 <= z1; }
	/** Blocks from a place to the nearest point of the box, 0 inside. */
	public double far(double x, double y, double z) {
		double dx = Math.max(0, Math.max(x0 - x, x - x1 - 1)), dy = Math.max(0, Math.max(y0 - y, y - y1 - 1)), dz = Math.max(0, Math.max(z0 - z, z - z1 - 1));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** "12 x 6 x 9", width, height, depth. */
	public String size() { return ((long) x1 - x0 + 1) + " x " + ((long) y1 - y0 + 1) + " x " + ((long) z1 - z0 + 1); }
}
