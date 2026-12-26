package dev.season.events;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/** Finds the way of the cart over the land around it: level ground first, slopes if needed, water if there is nothing else, never through a home. */
final class CartPath {
	/** Not loaded: nobody knows what is there. */
	static final int UNKNOWN = Integer.MIN_VALUE;

	/** The land, seen from above. */
	interface Land {
		/** Where feet would stand, or {@link #UNKNOWN}. */
		int height(int x, int z);
		boolean water(int x, int z);
		/** Somebody's home. */
		boolean closed(int x, int z);
	}

	record Step(int x, int y, int z) {}

	private record Open(int cell, double guess) {}

	private CartPath() {}

	/**
	 * The way from one place to another, both included, as far as it can be seen. If the end cannot be reached, it ends as near to it as possible.
	 * @param reach how far to look to each side of the start
	 */
	static List<Step> find(Land land, int x, int z, int toX, int toZ, int reach) {
		int n = reach * 2 + 1, cells = n * n, start = reach * n + reach;
		int[] y = new int[cells];
		boolean[] wet = new boolean[cells], closed = new boolean[cells];
		for (int i = 0; i < cells; i++) {
			int wx = x - reach + i % n, wz = z - reach + i / n;
			y[i] = land.height(wx, wz);
			if (y[i] == UNKNOWN) continue;
			wet[i] = land.water(wx, wz);
			closed[i] = land.closed(wx, wz);
		}
		if (y[start] == UNKNOWN) return List.of();
		int gx = toX - x + reach, gz = toZ - z + reach;
		double[] cost = new double[cells];
		int[] from = new int[cells];
		boolean[] done = new boolean[cells];
		Arrays.fill(cost, Double.MAX_VALUE);
		Arrays.fill(from, -1);
		cost[start] = 0;
		PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		open.add(new Open(start, 0));
		int best = start;
		double nearest = Math.hypot(gx - reach, gz - reach);
		while (!open.isEmpty()) {
			int c = open.poll().cell;
			if (done[c]) continue;
			done[c] = true;
			int cx = c % n, cz = c / n;
			double far = Math.hypot(gx - cx, gz - cz);
			if (far < nearest - 1e-9) { nearest = far; best = c; }
			if (far < 1) break;
			for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
				int ox = cx + dx, oz = cz + dz, o = oz * n + ox;
				if (dx == 0 && dz == 0 || ox < 0 || oz < 0 || ox >= n || oz >= n || done[o] || y[o] == UNKNOWN || closed[o] && !closed[c]) continue;
				double now = cost[c] + (dx != 0 && dz != 0 ? 1.4142 : 1) * (1 + climb(Math.abs(y[o] - y[c])) + (wet[o] ? 5 : 0) + narrow(y, n, ox, oz));
				if (now >= cost[o]) continue;
				cost[o] = now;
				from[o] = c;
				open.add(new Open(o, now + Math.hypot(gx - ox, gz - oz)));
			}
		}
		ArrayDeque<Step> way = new ArrayDeque<>();
		for (int c = best; c >= 0; c = from[c]) way.addFirst(new Step(x - reach + c % n, y[c], z - reach + c / n));
		return new ArrayList<>(way);
	}

	/** Steps up to one block are nothing special, everything higher is only taken when there is no way around. */
	private static double climb(int by) { return by == 0 ? 0 : by == 1 ? .8 : by == 2 ? 14 : 40 + by * 12; }

	/** The cart is wider than one block: trunks and walls beside it are avoided. */
	private static double narrow(int[] y, int n, int x, int z) {
		double all = 0;
		for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
			int ox = x + dx, oz = z + dz;
			if (ox >= 0 && oz >= 0 && ox < n && oz < n && y[oz * n + ox] != UNKNOWN && y[oz * n + ox] - y[z * n + x] > 1) all += 2.5;
		}
		return all;
	}
}
