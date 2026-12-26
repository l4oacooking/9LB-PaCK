package dev.season.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Sets a page of the newspaper: a big story, columns, a box with numbers and small ads. It knows nothing about the game and draws through {@link Ink}, so it can be looked at without starting it. */
public final class Paper {
	/** The small letters of the stories, the fat ones of the headlines, and those twice as large. */
	public enum Type {
		BODY(10), HEAD(13), BIG(25);
		/** From one line to the next. */
		public final int line;
		Type(int line) { this.line = line; }
	}

	/** What the page is drawn with. {@code y} is always the top of the letters. */
	public interface Ink {
		int width(Type type, String text);
		void text(Type type, String text, int x, int y, int color);
		void fill(int x, int y, int w, int h, int color);
		/** The name of the paper, {@link #TITLE_W} x {@link #TITLE_H}. */
		void title(int x, int y);
		/** A part of an engraving of {@link #ART_W} x {@link #ART_H}. */
		void art(String name, int x, int y, int w, int h, int u, int v);
		void face(Object who, int x, int y, int size);
		void thing(Object picture, int x, int y, int size);
	}

	/** @param who whose face to show, or null @param picture a thing to show instead of an engraving, or null @param photo whether that thing is a photo, which is printed large @param sad whether the one it is about has seen better days */
	public record Article(String headline, String body, String art, Object who, Object picture, boolean photo, boolean sad) {}
	public record Number(String what, String who, String value) {}
	public record Page(int number, long day, String weather, String motto, List<Article> articles, List<Number> numbers, List<String> ads) {}

	@FunctionalInterface private interface Mark { void draw(Ink ink, int x, int y); }
	private record Placed(int x, int y, int h, Mark mark) {}

	public static final int TITLE_W = 224, TITLE_H = 34, ART_W = 156, ART_H = 84;
	/** How high the photo of the big story is. */
	private static final int PHOTO = 108;
	public static final int INK = 0xff2a2017, SOFT = 0xff6a5a44, LINE = 0xff8d7b5e, SHADE = 0x18503a1c;
	private static final int EDGE = 9, GAP = 13;
	/** Printed over everything in colour, so that it looks as if it had come out of the same machine as the rest. */
	private static final int WASH = 0x3ce4d7b4;
	/** What an engraving is about, for places where only a part of it fits: across, down. */
	private static final Map<String, int[]> FOCUS = Map.ofEntries(Map.entry("bed", new int[] {66, 52}), Map.entry("cactus", new int[] {84, 40}), Map.entry("cart", new int[] {84, 50}), Map.entry("cave", new int[] {76, 50}), Map.entry("creeper", new int[] {84, 32}),
		Map.entry("dragon", new int[] {78, 30}), Map.entry("fall", new int[] {84, 44}), Map.entry("fire", new int[] {78, 48}), Map.entry("fish", new int[] {54, 34}), Map.entry("grave", new int[] {86, 44}), Map.entry("lava", new int[] {78, 40}),
		Map.entry("money", new int[] {78, 48}), Map.entry("moon", new int[] {78, 40}), Map.entry("nether", new int[] {78, 48}), Map.entry("night", new int[] {92, 48}), Map.entry("press", new int[] {86, 32}), Map.entry("snow", new int[] {78, 56}),
		Map.entry("storm", new int[] {74, 42}), Map.entry("swords", new int[] {78, 38}), Map.entry("trophy", new int[] {78, 36}), Map.entry("village", new int[] {80, 42}), Map.entry("void", new int[] {80, 44}), Map.entry("wither", new int[] {78, 26}));

	private final List<Placed> marks = new ArrayList<>();
	private int height;

	private Paper() {}

	public int height() { return height; }

	/** Where to cut a piece of this size out of an engraving: from the left, from the top. */
	public static int[] cut(String art, int w, int h) {
		int[] at = FOCUS.getOrDefault(art, new int[] {ART_W / 2, ART_H / 2});
		return new int[] {Math.clamp(at[0] - w / 2, 0, Math.max(0, ART_W - w)), Math.clamp(at[1] - h / 2, 0, Math.max(0, ART_H - h))};
	}

	/** Draws the part between {@code top} and {@code bottom} of the screen. */
	public void draw(Ink ink, int x, int y, int top, int bottom) { for (Placed p : marks) if (y + p.y + p.h > top && y + p.y < bottom) p.mark.draw(ink, x + p.x, y + p.y); }

	private void put(int x, int y, int h, Mark mark) { marks.add(new Placed(x, y, h, mark)); height = Math.max(height, y + h); }
	private void rule(int x, int y, int w, int h, int color) { put(x, y, h, (g, X, Y) -> g.fill(X, Y, w, h, color)); }
	private void text(Type t, String s, int x, int y, int color) { put(x, y, t.line, (g, X, Y) -> g.text(t, s, X, Y, color)); }
	private void center(Ink ink, Type t, String s, int middle, int y, int color) { text(t, s, middle - ink.width(t, s) / 2, y, color); }

	public static Paper set(Page p, int w, Ink ink) {
		Paper out = new Paper();
		int in = w - EDGE * 2, y = out.top(p, w, in, ink);
		if (!p.articles.isEmpty()) y = out.lead(p.articles.getFirst(), y, in, ink) + 5;
		out.rule(EDGE, y, in, 1, INK);
		y = out.columns(p, y + 6, in, ink) + 6;
		out.rule(EDGE, y, in, 1, INK);
		out.center(ink, Type.BODY, fit(ink, "Printed in a cellar. Blame the parrot for mistakes.", in), w / 2, y + 4, SOFT);
		out.height = y + 18;
		return out;
	}

	private int top(Page p, int w, int in, Ink ink) {
		String left = "No. " + p.number, right = "1 emerald";
		text(Type.BODY, left, EDGE, 6, SOFT);
		text(Type.BODY, right, w - EDGE - ink.width(Type.BODY, right), 6, SOFT);
		center(ink, Type.BODY, fit(ink, p.motto, in - 2 * Math.max(ink.width(Type.BODY, left), ink.width(Type.BODY, right)) - 12), w / 2, 6, SOFT);
		put((w - TITLE_W) / 2, 16, TITLE_H, Ink::title);
		if (in > TITLE_W + 40) for (int side = 0; side < 2; side++) {
			// Little ornaments left and right of the name.
			int len = (in - TITLE_W) / 2 - 8, x = side == 0 ? EDGE : w - EDGE - len;
			rule(x, 33, len, 1, INK);
			rule(x + len / 2 - 2, 31, 5, 5, INK);
			rule(x + len / 2 - 1, 32, 3, 3, 0xffe4d7b4);
		}
		rule(EDGE, 52, in, 2, INK);
		String day = "GAME DAY " + p.day;
		text(Type.BODY, day, EDGE, 57, INK);
		String full = "Weather: " + p.weather, weather = fit(ink, ink.width(Type.BODY, full) <= in - ink.width(Type.BODY, day) - 14 ? full : p.weather, in - ink.width(Type.BODY, day) - 14);
		text(Type.BODY, weather, w - EDGE - ink.width(Type.BODY, weather), 57, INK);
		rule(EDGE, 67, in, 1, INK);
		return 74;
	}

	private int lead(Article a, int y, int in, Ink ink) {
		String head = a.headline.toUpperCase(Locale.ROOT);
		Type t = Type.BIG;
		List<String> lines = wrap(ink, t, head, in);
		if (lines.size() > (in > 300 ? 3 : 2)) lines = wrap(ink, t = Type.HEAD, head, in);
		lines = even(ink, t, head, in, lines);
		for (String l : lines) { center(ink, t, l, EDGE + in / 2, y, INK); y += t.line; }
		y += 3;
		boolean beside = in >= ART_W + 110;
		int pw = a.photo ? PHOTO - 12 : Math.min(ART_W, in), ph = a.photo ? PHOTO : ART_H, px = beside ? EDGE : EDGE + (in - pw) / 2;
		picture(a, px + 1, y + 1, pw - 2, ph - 2);
		int under = y + ph + 4, tx = beside ? EDGE + pw + 9 : EDGE, tw = beside ? in - pw - 9 : in;
		int ty = story(a.body, tx, beside ? y : under, tw, true, ink) + 2;
		if (a.who != null) ty = portrait(a, tx, Math.max(ty, beside ? under - 21 : 0), tw, ink);
		return Math.max(ty, under);
	}

	/** The engraving, or the thing itself on a table, or a photo on a dark plate. */
	private void picture(Article a, int x, int y, int w, int h) {
		put(x - 1, y - 1, h + 2, (g, X, Y) -> {
			g.fill(X, Y, w + 2, h + 2, INK);
			if (a.photo) {
				int size = Math.min(h, w * 16 / 13) - 4;
				g.fill(X + 2, Y + 2, w - 2, h - 2, 0xff4d4030);
				for (int line = 0; line < h - 2; line += 3) g.fill(X + 2, Y + 2 + line, w - 2, 1, 0xff5b4c39);
				g.thing(a.picture, X + 1 + (w - size) / 2, Y + 1 + (h - size) / 2, size);
				g.fill(X + 2, Y + 2, w - 2, h - 2, 0x20e4c890);
				return;
			}
			g.fill(X + 1, Y + 1, w, h, 0xffe9dfc2);
			if (a.picture == null) { int[] at = cut(a.art, w, h); g.art(a.art, X + 1, Y + 1, w, h, at[0], at[1]); return; }
			g.art("table", X + 1, Y + 1, w, h, (ART_W - w) / 2, ART_H - h);
			int size = h >= 60 ? 48 : 32, sx = X + 1 + (w - size) / 2, sy = Y + 1 + h - size - h / 7;
			g.thing(a.picture, sx, sy, size);
			g.fill(sx, sy, size, size, WASH);
		});
	}

	/** A small face with the caption beside it. */
	private int portrait(Article a, int x, int y, int w, Ink ink) {
		put(x, y, 18, (g, X, Y) -> { g.fill(X, Y, 18, 18, INK); g.face(a.who, X + 1, Y + 1, 16); g.fill(X + 1, Y + 1, 16, 16, WASH); });
		String[] s = a.photo ? new String[] {"Seen, taken and sent in", "by this loyal reader."} : new String[] {"Pictured: the person in", a.sad ? "question, on a better day." : "question, as we know them."};
		// In a small window the column is narrow.
		if (Math.max(ink.width(Type.BODY, s[0]), ink.width(Type.BODY, s[1])) > w - 24) s = a.photo ? new String[] {"Sent in by", "a loyal reader."} : a.sad ? new String[] {"Pictured", "on a better day."} : new String[] {"Pictured: the", "one in question."};
		for (int i = 0; i < 2; i++) text(Type.BODY, fit(ink, s[i], w - 24), x + 22, y + i * 9, SOFT);
		return y + 20;
	}

	private int columns(Page p, int top, int in, Ink ink) {
		int n = in >= 310 ? 3 : 2, w = (in - (n - 1) * GAP) / n;
		int[] y = new int[n];
		java.util.Arrays.fill(y, top);
		List<Article> small = p.articles.size() > 1 ? p.articles.subList(1, p.articles.size()) : List.of();
		int drawn = 0;
		for (Article a : small) {
			int c = shortest(y), x = EDGE + c * (in + GAP) / n;
			y[c] = star(x, y[c], w, top);
			for (String l : wrap(ink, Type.HEAD, a.headline.toUpperCase(Locale.ROOT), w)) { text(Type.HEAD, l, x, y[c], INK); y[c] += Type.HEAD.line; }
			y[c] += 2;
			if (a.picture != null || a.art != null && !a.art.isEmpty() && drawn++ % 2 == 0) {
				int h = a.photo ? 88 : 46;
				picture(a, x + 1, y[c] + 1, Math.min(w, ART_W) - 2, h - 2);
				y[c] += h + 3;
			}
			y[c] = story(a.body, x, y[c], w, false, ink) + 5;
		}
		if (!p.numbers.isEmpty()) { int c = shortest(y), x = EDGE + c * (in + GAP) / n; y[c] = numbers(p.numbers, x, star(x, y[c], w, top), w, ink) + 6; }
		for (int i = 0; i < p.ads.size(); i++) {
			int c = shortest(y), x = EDGE + c * (in + GAP) / n;
			// Only fill holes: the page ends where the longest story ends.
			if (i >= 2 && java.util.Arrays.stream(y).max().orElse(0) - y[c] < 34) break;
			y[c] = ad(p.ads.get(i), x, y[c], w, ink) + 6;
		}
		int end = java.util.Arrays.stream(y).max().orElse(top);
		for (int c = 1; c < n; c++) rule(EDGE + c * (in + GAP) / n - GAP / 2 - 1, top - 2, 1, end - top, LINE);
		return end;
	}

	private static int shortest(int[] y) {
		int c = 0;
		for (int i = 1; i < y.length; i++) if (y[i] < y[c]) c = i;
		return c;
	}

	/** Three little marks between two stories. */
	private int star(int x, int y, int w, int top) {
		if (y == top) return y;
		rule(x + w / 2 - 16, y + 1, 12, 1, LINE);
		rule(x + w / 2 - 1, y, 3, 3, INK);
		rule(x + w / 2 + 5, y + 1, 12, 1, LINE);
		return y + 9;
	}

	private int numbers(List<Number> numbers, int x, int y, int w, Ink ink) {
		int from = y;
		rule(x, y, w, 13, INK);
		String title = "BY THE NUMBERS";
		text(Type.BODY, title, x + (w - ink.width(Type.BODY, title)) / 2, y + 3, 0xffeadfc0);
		y += 17;
		for (Number n : numbers) {
			int v = ink.width(Type.BODY, n.value);
			text(Type.BODY, fit(ink, n.what, w - 8), x + 4, y, SOFT);
			text(Type.BODY, fit(ink, n.who, w - v - 14), x + 4, y + 9, INK);
			text(Type.BODY, n.value, x + w - 4 - v, y + 9, INK);
			y += 21;
			rule(x + 4, y - 2, w - 8, 1, 0x408d7b5e);
			y += 1;
		}
		frame(x, from, w, y - from, INK);
		return y;
	}

	private int ad(String s, int x, int y, int w, Ink ink) {
		int from = y;
		y += 5;
		for (String l : wrap(ink, Type.BODY, s, w - 12)) { text(Type.BODY, l, x + 6 + (w - 12 - ink.width(Type.BODY, l)) / 2, y, INK); y += Type.BODY.line; }
		y += 3;
		frame(x, from, w, y - from, LINE);
		return y;
	}

	private void frame(int x, int y, int w, int h, int color) {
		rule(x, y, w, 1, color);
		rule(x, y + h - 1, w, 1, color);
		put(x, y, h, (g, X, Y) -> { g.fill(X, Y, 1, h, color); g.fill(X + w - 1, Y, 1, h, color); });
	}

	/** A story with both edges straight, like a real one. Returns where it ends. */
	private int story(String s, int x, int y, int w, boolean initial, Ink ink) {
		for (String part : s.split("\n")) { y = part(part, x, y, w, initial, ink) + 2; initial = false; }
		return y - 2;
	}

	private int part(String s, int x, int y, int w, boolean initial, Ink ink) {
		int in = 0, lines = 0;
		if (initial && s.length() > 60 && Character.isLetter(s.charAt(0)) && s.charAt(0) < 128) {
			String first = s.substring(0, 1).toUpperCase(Locale.ROOT);
			text(Type.BIG, first, x, y, INK);
			in = ink.width(Type.BIG, first) + 2;
			s = s.substring(1).stripLeading();
			lines = 2;
		}
		List<String> words = new ArrayList<>(List.of(s.split(" +")));
		for (int row = 0; !words.isEmpty(); row++) {
			int left = row < lines ? in : 0, room = w - left, used = 0, n = 0, space = ink.width(Type.BODY, " ");
			while (n < words.size()) {
				int more = ink.width(Type.BODY, words.get(n)) + (n > 0 ? space : 0);
				if (n > 0 && used + more > room) break;
				used += more;
				n++;
			}
			if (n == 1 && used > room) {
				// A word that is wider than the column is cut in two.
				String word = words.getFirst();
				int cut = word.length() - 1;
				while (cut > 1 && ink.width(Type.BODY, word.substring(0, cut) + "-") > room) cut--;
				words.set(0, word.substring(cut));
				text(Type.BODY, word.substring(0, cut) + "-", x + left, y, INK);
				y += Type.BODY.line;
				continue;
			}
			boolean last = n == words.size();
			int spare = last || n < 2 || room - used > (n - 1) * 5 ? 0 : room - used, at = x + left;
			for (int i = 0; i < n; i++) {
				String word = words.get(i);
				text(Type.BODY, word, at, y, INK);
				at += ink.width(Type.BODY, word) + space + (i < n - 1 ? spare / (n - 1) + (i < spare % (n - 1) ? 1 : 0) : 0);
			}
			words.subList(0, n).clear();
			y += Type.BODY.line;
			if (words.isEmpty() && row + 1 < lines) y += Type.BODY.line * (lines - row - 1);
		}
		return y;
	}

	static List<String> wrap(Ink ink, Type t, String s, int w) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : s.strip().split(" +")) {
			String more = line.isEmpty() ? word : line + " " + word;
			if (ink.width(t, more) <= w) { line = more; continue; }
			if (!line.isEmpty()) out.add(line);
			line = word;
			while (ink.width(t, line) > w && line.length() > 2) {
				int cut = line.length() - 1;
				while (cut > 1 && ink.width(t, line.substring(0, cut) + "-") > w) cut--;
				out.add(line.substring(0, cut) + "-");
				line = line.substring(cut);
			}
		}
		if (!line.isEmpty()) out.add(line);
		return out;
	}

	/** The same number of lines, but about equally long, so that no single word is left over under a headline. */
	private static List<String> even(Ink ink, Type t, String s, int w, List<String> lines) {
		if (lines.size() < 2) return lines;
		// Not narrower than the longest word, or that one would be cut in two.
		int from = Math.max(w / 2, java.util.Arrays.stream(s.split(" +")).mapToInt(word -> ink.width(t, word)).max().orElse(0) - 1), to = w;
		while (to - from > 1) { int mid = (from + to) / 2; if (wrap(ink, t, s, mid).size() <= lines.size()) to = mid; else from = mid; }
		return wrap(ink, t, s, to);
	}

	static String fit(Ink ink, String s, int w) {
		if (ink.width(Type.BODY, s) <= w) return s;
		int cut = s.length();
		while (cut > 0 && ink.width(Type.BODY, s.substring(0, cut).stripTrailing() + "...") > w) cut--;
		return cut == 0 ? "" : s.substring(0, cut).stripTrailing() + "...";
	}
}
