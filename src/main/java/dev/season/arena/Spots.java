package dev.season.arena;

import java.util.function.IntFunction;

/** Where to stand: the sums behind {@link Match#spot} and {@link Match#ground}. */
final class Spots {
	/** What a block is for somebody who wants to stand there. */
	enum Kind { FREE, SOLID, LIQUID, /** Trees and the like: solid, but nobody wants to start on top of one. */ TREE }

	private Spots() {}

	/** The middle of the n-th of {@code of} places on a circle, as {x, z} from its middle. */
	static double[] ring(int n, int of, double radius) {
		double a = 2 * Math.PI * n / Math.max(1, of);
		return new double[] { Math.sin(a) * radius, -Math.cos(a) * radius };
	}

	/** How bad a place is that is so far away and so much higher. A step or a slope does not matter, a roof does; below ground is as bad as above. */
	static double detour(double off, int higher) { return off + 4 * Math.max(0, Math.abs(higher) - 1); }

	/** Whether somebody got over the border in a way nobody can walk: from inside to outside and more than 3 blocks within one tick. */
	static boolean jumped(double fromX, double fromZ, double x, double z, double minX, double minZ, double maxX, double maxZ) {
		boolean was = fromX >= minX && fromX <= maxX && fromZ >= minZ && fromZ <= maxZ, is = x >= minX && x <= maxX && z >= minZ && z <= maxZ;
		return was && !is && Math.hypot(x - fromX, z - fromZ) > 3;
	}

	/** Looking from there to the middle, as the game counts: 0 = south, 90 = west. */
	static float inwards(double x, double z) { return x == 0 && z == 0 ? 0 : (float) Math.toDegrees(Math.atan2(x, -z)); }

	/** The one in the middle of these numbers. One player far away does not move it, as an average would. */
	static double median(java.util.List<Double> all) {
		java.util.List<Double> in = all.stream().sorted().toList();
		int n = in.size();
		return n == 0 ? 0 : (in.get((n - 1) / 2) + in.get(n / 2)) / 2;
	}

	/**
	 * The highest block one can stand on with two free blocks above. A tree does not count as long as there is ground below it.
	 * @return {@code bottom - 1} if there is nothing to stand on
	 */
	static int ground(int top, int bottom, IntFunction<Kind> at) {
		int onTree = bottom - 1, free = 2;
		for (int y = top; y >= bottom; y--) {
			Kind k = at.apply(y);
			if (k == Kind.FREE) { free++; continue; }
			// Water and lava are not left behind: whoever would stand below them would drown.
			if (k == Kind.LIQUID) return y;
			if (free >= 2) { if (k == Kind.SOLID) return y; if (onTree < bottom) onTree = y; }
			free = 0;
		}
		return onTree;
	}
}
