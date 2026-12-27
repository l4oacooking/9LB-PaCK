package dev.season.market;

/**
 * How big the thing on a shop item is and where it stands, without the game. Everything in blocks. Sideways and to the back it counts from the middle of the block, before it is turned: the front looks north, a wall is in the south.
 * @param x where the middle of the model goes @param box what is seen of it then
 */
public record Fit(double scale, double x, double y, double z, Box box) {
	/** A bit bigger than in an item frame, where a sprite is .5 wide and a block .25. */
	private static final double SPRITE = .62, SMALLEST = .32, BIGGEST = .62, GAP = .015;
	/** So that one can click it with ease, also a feather seen from the side. */
	private static final double WIDE = .24, DEEP = .1, HIGH = .2;

	public enum On { FLOOR, WALL, CEILING }

	public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {
		public double wide() { return x1 - x0; }
		public double high() { return y1 - y0; }
		public double deep() { return z1 - z0; }
		public double widest() { return Math.max(wide(), Math.max(high(), deep())); }
		/** A picture, not a body. */
		public boolean flat() { return deep() < widest() * .35; }
		/** Lies on its back, like a carpet. */
		public boolean lies() { return high() < widest() * .3; }
		/** Stood up, so that what was its top looks to the front. */
		public Box stood() { return new Box(x0, z0, -y1, x1, z1, -y0); }
	}

	/**
	 * @param seen the pixels of the model that are not empty @param whole the model with its empty edge, so that a small thing stays smaller than a large one
	 * @param sink how far the top of the block below lies under this one
	 */
	public static Fit of(Box seen, Box whole, On on, double sink) {
		double widest = Math.max(.01, seen.widest()), scale = whole.flat() ? SPRITE / Math.max(.01, whole.widest()) : 1;
		scale *= Math.clamp(widest * scale, SMALLEST, BIGGEST) / (widest * scale);
		double x = -(seen.x0 + seen.x1) / 2 * scale;
		double y = switch (on) { case FLOOR -> .002 - sink - seen.y0 * scale; case WALL -> .5 - (seen.y0 + seen.y1) / 2 * scale; case CEILING -> 1 - GAP - seen.y1 * scale; };
		// At a wall its back lies against it, elsewhere it stands in the middle.
		double z = on == On.WALL ? .5 - GAP - seen.z1 * scale : -(seen.z0 + seen.z1) / 2 * scale;
		return new Fit(scale, x, y, z, new Box(seen.x0 * scale + x, seen.y0 * scale + y, seen.z0 * scale + z, seen.x1 * scale + x, seen.y1 * scale + y, seen.z1 * scale + z));
	}

	/** The box around it in the block, after it was turned. Never thinner than what one can aim at. @param yaw where the front looks, as with players: 0 = south, 90 = west */
	public Box outline(On on, float yaw) {
		double w = Math.max(0, WIDE - box.wide()) / 2, h = Math.max(0, HIGH - box.high()), d = Math.max(0, DEEP - box.deep());
		// It grows away from what the thing stands on or hangs at.
		double up = on == On.FLOOR ? 1 : on == On.WALL ? .5 : 0, back = on == On.WALL ? 0 : .5;
		Box b = new Box(box.x0 - w, box.y0 - h * (1 - up), box.z0 - d * (1 - back), box.x1 + w, box.y1 + h * up, box.z1 + d * back);
		double a = Math.toRadians(180 - yaw), cos = Math.cos(a), sin = Math.sin(a), x0 = 9, x1 = -9, z0 = 9, z1 = -9;
		for (double x : new double[] { b.x0, b.x1 }) for (double z : new double[] { b.z0, b.z1 }) {
			double tx = x * cos + z * sin, tz = z * cos - x * sin;
			x0 = Math.min(x0, tx);
			x1 = Math.max(x1, tx);
			z0 = Math.min(z0, tz);
			z1 = Math.max(z1, tz);
		}
		return new Box(x0 + .5, b.y0, z0 + .5, x1 + .5, b.y1, z1 + .5);
	}

	/** How far something sinks onto the block below it, whose top is this high: chests, paths and farmland. Not onto lower ones, because then one would click the block below instead. */
	public static double sink(double top) { return top >= .75 && top < 1 ? 1 - top : 0; }
}
