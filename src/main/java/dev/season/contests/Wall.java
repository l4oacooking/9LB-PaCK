package dev.season.contests;

import java.util.ArrayList;
import java.util.List;

/**
 * Which panels of a wall make one screen together. Squares are counted to the right and upwards, as somebody sees them who looks at the wall.
 * Panels side by side make a row; rows that begin and end at the same place make a rectangle; what is larger than the largest screen is cut into several.
 * Every panel belongs to exactly one screen, whichever of them is asked.
 */
public final class Wall {
	public static final int WIDEST = 9, HIGHEST = 6;
	/** Nobody builds a longer wall, and it keeps the search short. */
	private static final int FAR = 128;

	@FunctionalInterface public interface Panels { boolean at(int right, int up); }

	/** @param left and @param bottom the first square of the screen, counted from the panel that was asked */
	public record Area(int left, int bottom, int width, int height) {
		public boolean corner() { return left == 0 && bottom == 0; }
	}

	private Wall() {}

	/** The screen that the panel at 0, 0 belongs to. */
	public static Area around(Panels p) {
		Area all = whole(p);
		return cut(all, all.left - all.left / WIDEST * WIDEST, all.bottom - all.bottom / HIGHEST * HIGHEST);
	}

	/** Every screen of the wall that the panel at 0, 0 is part of: one more panel at the left end moves all the borders between them. */
	public static List<Area> all(Panels p) {
		Area all = whole(p);
		List<Area> out = new ArrayList<>();
		for (int up = 0; up < all.height; up += HIGHEST) for (int right = 0; right < all.width; right += WIDEST) out.add(cut(all, all.left + right, all.bottom + up));
		return out;
	}

	private static Area cut(Area all, int left, int bottom) { return new Area(left, bottom, Math.min(WIDEST, all.left + all.width - left), Math.min(HIGHEST, all.bottom + all.height - bottom)); }

	/** The rectangle, however large it is. */
	private static Area whole(Panels p) {
		int from = 0, to = 0, low = 0, high = 0;
		while (from > -FAR && p.at(from - 1, 0)) from--;
		while (to < FAR && p.at(to + 1, 0)) to++;
		while (low > -FAR && row(p, from, to, low - 1)) low--;
		while (high < FAR && row(p, from, to, high + 1)) high++;
		return new Area(from, low, to - from + 1, high - low + 1);
	}

	private static boolean row(Panels p, int from, int to, int up) {
		if (p.at(from - 1, up) || p.at(to + 1, up)) return false;
		for (int x = from; x <= to; x++) if (!p.at(x, up)) return false;
		return true;
	}
}
