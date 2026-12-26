package dev.season.races;

/** Where the building plots lie: a square of squares around the middle, with enough air between them that nobody can reach over. */
record Plots(int count) {
	/** Half of a plot without its middle block, the distance between two middles, how deep one may dig and how high one may build. */
	static final int HALF = 10, STEP = 34, DEEP = 3, HIGH = 32;

	int columns() { return Math.max(1, (int) Math.ceil(Math.sqrt(count))); }
	private int rows() { return Math.max(1, (count + columns() - 1) / columns()); }

	/** The middle of plot n, as blocks from the middle of all. The last row stands in the middle, too. */
	int x(int n) { int cols = columns(), row = n / cols, inRow = row == rows() - 1 ? count - row * cols : cols; return (int) Math.round((n % cols - (inRow - 1) / 2.0) * STEP); }
	int z(int n) { return (int) Math.round((n / columns() - (rows() - 1) / 2.0) * STEP); }

	/** Half of the whole field with some air around it. */
	int radius() { return (columns() - 1) * STEP / 2 + HALF + 14; }

	/** Whether a block belongs to plot n; y counts from its lawn, which is 0. */
	boolean inside(int n, int x, int y, int z) { return Math.abs(x - x(n)) <= HALF && Math.abs(z - z(n)) <= HALF && y > -DEEP && y <= HIGH; }
	/** A little more than that, for people who walk around it. */
	boolean near(int n, double x, double z, double more) { return Math.abs(x - x(n) - 0.5) <= HALF + 0.5 + more && Math.abs(z - z(n) - 0.5) <= HALF + 0.5 + more; }
}
