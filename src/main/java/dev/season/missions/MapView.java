package dev.season.missions;

/** Which part of the world a small map shows. North is up. Without Minecraft, so that it can be tested. */
public final class MapView {
	private static final double CLOSEST = 2, FARTHEST = .002;
	private static final String[] WAYS = { "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west" };
	/** The block in the middle, and how many pixels one block takes. */
	public double x, z, scale = 1;
	private int w = 100, h = 100;

	public void size(int w, int h) { this.w = Math.max(1, w); this.h = Math.max(1, h); }

	/** Shows all these places with some space around them, but never closer than half a pixel per block. @param at x and z of each place, one after the other */
	public void fit(double[] at, int margin) {
		if (at.length < 2) return;
		double x0 = at[0], x1 = at[0], z0 = at[1], z1 = at[1];
		for (int i = 2; i + 1 < at.length; i += 2) { x0 = Math.min(x0, at[i]); x1 = Math.max(x1, at[i]); z0 = Math.min(z0, at[i + 1]); z1 = Math.max(z1, at[i + 1]); }
		x = (x0 + x1) / 2;
		z = (z0 + z1) / 2;
		scale = Math.clamp(Math.min(Math.max(10, w - 2 * margin) / Math.max(1, x1 - x0), Math.max(10, h - 2 * margin) / Math.max(1, z1 - z0)), FARTHEST, .5);
	}

	/** Pixels from the left and from the top edge. */
	public double px(double blockX) { return w / 2.0 + (blockX - x) * scale; }
	public double py(double blockZ) { return h / 2.0 + (blockZ - z) * scale; }

	/** Closer or farther, while the place under the mouse stays where it is. */
	public void zoom(double by, double mouseX, double mouseY) {
		double bx = x + (mouseX - w / 2.0) / scale, bz = z + (mouseY - h / 2.0) / scale;
		scale = Math.clamp(scale * by, FARTHEST, CLOSEST);
		x = bx - (mouseX - w / 2.0) / scale;
		z = bz - (mouseY - h / 2.0) / scale;
	}

	public void drag(double pixelsX, double pixelsY) { x -= pixelsX / scale; z -= pixelsY / scale; }

	/** Blocks between two lines of the grid: 10, 20, 50, 100... so that they are never closer than this many pixels. */
	public int grid(int pixels) {
		for (long step = 10; ; step *= 10) for (int k : new int[] { 1, 2, 5 }) if (step * k * scale >= pixels || step * k >= 1_000_000) return (int) (step * k);
	}

	/** "north-east": where a place lies, seen from another one. Empty if it is the same place. */
	public static String way(double dx, double dz) {
		if (Math.hypot(dx, dz) < 1) return "";
		return WAYS[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45), 8)];
	}

	/** "NE" for "north-east". */
	public static String shortWay(double dx, double dz) {
		StringBuilder all = new StringBuilder();
		for (String part : way(dx, dz).split("-")) if (!part.isEmpty()) all.append(Character.toUpperCase(part.charAt(0)));
		return all.toString();
	}

	/** "12 blocks", "3,400 blocks". */
	public static String far(double blocks) { long n = Math.round(blocks); return String.format(java.util.Locale.ROOT, "%,d", n) + (n == 1 ? " block" : " blocks"); }
}
