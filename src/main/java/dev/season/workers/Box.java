package dev.season.workers;

/** A box of blocks, both ends inside. Cells have numbers in the order in which they are dug: layer by layer from the top, each in a snake, so the next one is always beside the last. */
public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
	/** Farther apart than this the one corner cannot be seen from the other. */
	public static final int LONGEST = 64;

	public static Box of(int ax, int ay, int az, int bx, int by, int bz) {
		return new Box(Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz), Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz));
	}

	public int w() { return x1 - x0 + 1; }
	public int h() { return y1 - y0 + 1; }
	public int d() { return z1 - z0 + 1; }
	public long cells() { return (long) w() * h() * d(); }
	public boolean fits() { return w() <= LONGEST && h() <= LONGEST && d() <= LONGEST; }
	public boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }

	/** Higher at the top and lower at the bottom, inside the world. */
	public Box grown(int up, int down, int bottom, int top) { return new Box(x0, Math.max(bottom, y0 - down), z0, x1, Math.min(top, y1 + up), z1); }

	/** How much of { up, down } may stay when the box itself is {@code h} high: all together no higher than anybody can see. */
	public static int[] room(int h, int up, int down) {
		int left = Math.max(0, LONGEST - h), high = Math.clamp(up, 0, left);
		return new int[] { high, Math.clamp(down, 0, left - high) };
	}

	/** The place of cell number {@code n} as { x, y, z }. */
	public int[] cell(long n) {
		int layer = (int) (n / ((long) w() * d())), in = (int) (n % ((long) w() * d()));
		// Every second layer is walked backwards, so it begins below the end of the last one.
		if ((layer & 1) == 1) in = w() * d() - 1 - in;
		boolean alongX = w() >= d();
		int across = alongX ? w() : d(), row = in / across, step = in % across;
		if ((row & 1) == 1) step = across - 1 - step;
		return new int[] { x0 + (alongX ? step : row), y1 - layer, z0 + (alongX ? row : step) };
	}

	/** How many blocks it is from here to the outside at the nearest side, for climbing out. {@code out[0]}, {@code out[1]} become the place outside. */
	public void edge(double x, double z, double[] out) {
		double west = x - x0, east = x1 + 1 - x, north = z - z0, south = z1 + 1 - z, least = Math.min(Math.min(west, east), Math.min(north, south));
		out[0] = least == west ? x0 - 0.7 : least == east ? x1 + 1.7 : x;
		out[1] = least == west || least == east ? z : least == north ? z0 - 0.7 : z1 + 1.7;
	}
}
