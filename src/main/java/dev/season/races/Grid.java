package dev.season.races;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Places to stand before the start: beside each other first, then in rows behind. */
final class Grid {
	/** @param side blocks to the right of the middle @param back blocks behind the plate */
	record Slot(double side, double back) {}

	private Grid() {}

	/** All places that make sense, the best first. The caller takes those that are free. @param half how far to the side it goes @param gap between two of them @param rows how many rows behind the first */
	static List<Slot> slots(double half, double gap, int rows) {
		List<Slot> all = new ArrayList<>();
		int n = (int) Math.floor(half / gap + 1e-6);
		for (int row = 0; row <= rows; row++) for (int i = -n; i <= n; i++) all.add(new Slot(i * gap, row * gap));
		all.sort(Comparator.comparingDouble(Slot::back).thenComparingDouble(s -> Math.abs(s.side)).thenComparingDouble(Slot::side));
		return all;
	}

	/** Shoulder to shoulder on one plate: n of {@code of} between -half and +half. */
	static double squeeze(int n, int of, double half) { return of <= 1 ? 0 : -half + 2 * half * n / (of - 1); }
}
