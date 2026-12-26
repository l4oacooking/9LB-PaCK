package dev.season.contests;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Where things go on a screen of any shape: a row of 9 panels, a tower, or a phone. y goes down. */
public final class Layout {
	public record Box(float x, float y, float w, float h) {
		public float middleX() { return x + w / 2; }
		public float middleY() { return y + h / 2; }
		public float right() { return x + w; }
		public float bottom() { return y + h; }
		public Box inset(float by) { return new Box(x + by, y + by, Math.max(0, w - 2 * by), Math.max(0, h - 2 * by)); }
	}

	/** Lines of one text and how high each of them can be. */
	public record Lines(List<String> lines, float height) {}

	private Layout() {}

	/**
	 * As many cards as there are things, all the same size and as large as they fit, the last row in the middle.
	 * @param shape width of a card by its height @param most how high a card may be
	 */
	public static List<Box> cards(int n, Box in, float shape, float gap, float most) {
		if (n <= 0) return List.of();
		float best = 0;
		int columns = 1;
		for (int c = 1; c <= n; c++) {
			int rows = (n + c - 1) / c;
			float h = Math.min((in.h - (rows - 1) * gap) / rows, (in.w - (c - 1) * gap) / c / shape);
			if (h > best + .001f) { best = h; columns = c; }
		}
		best = Math.max(0, Math.min(best, most));
		int rows = (n + columns - 1) / columns;
		float w = best * shape, top = in.y + (in.h - rows * best - (rows - 1) * gap) / 2;
		List<Box> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			int row = i / columns, here = Math.min(columns, n - row * columns);
			out.add(new Box(in.x + (in.w - here * w - (here - 1) * gap) / 2 + i % columns * (w + gap), top + row * (best + gap), w, best));
		}
		return out;
	}

	/** Breaks a text where the letters get largest. @param width how wide a text is, for letters of height 1 @param most how high letters may be @param lines at most this many */
	public static Lines lines(String s, ToDoubleFunction<String> width, float w, float h, float most, int lines) {
		Lines best = fit(List.of(s), width, w, h, most);
		String[] words = s.split(" ");
		for (int n = 2; n <= Math.min(lines, words.length); n++) {
			// The narrowest column that still needs only n lines.
			double low = 0, high = width.applyAsDouble(s);
			for (int i = 0; i < 20; i++) { double mid = (low + high) / 2; List<String> broken = wrap(words, width, mid); if (broken != null && broken.size() <= n) high = mid; else low = mid; }
			List<String> broken = wrap(words, width, high + .001);
			if (broken == null) continue;
			Lines l = fit(broken, width, w, h, most);
			if (l.height > best.height * 1.05f) best = l;
		}
		return best;
	}

	private static Lines fit(List<String> lines, ToDoubleFunction<String> width, float w, float h, float most) {
		double widest = Math.max(.001, Collections.max(lines.stream().map(width::applyAsDouble).toList()));
		// A quarter of a letter stays free between two lines.
		return new Lines(lines, (float) Math.min(most, Math.min(w / widest, h / (lines.size() * 1.25 - .25))));
	}

	/** Null if one word alone is wider than that. */
	private static List<String> wrap(String[] words, ToDoubleFunction<String> width, double w) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : words) {
			if (width.applyAsDouble(word) > w) return null;
			String more = line.isEmpty() ? word : line + " " + word;
			if (line.isEmpty() || width.applyAsDouble(more) <= w) line = more; else { out.add(line); line = word; }
		}
		out.add(line);
		return out;
	}
}
