package dev.season.client.contests;

import dev.season.client.ui.Theme;
import dev.season.contests.Layout;

/** Something to paint a {@link Scene} on: a wall of panels, or a menu. x goes right, y goes down, one unit is a pixel of a block. */
abstract class Canvas {
	/** @param layer what is higher lies in front @param color white = as it is; see-through if its alpha is not full */
	abstract void image(String name, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color, int layer);
	/** A round picture that turns around the middle and covers the whole box. */
	abstract void spun(String name, Layout.Box box, float angle, int color, int layer);
	/** @param x the middle of the line @param y its top @param height of a capital letter with the space below it */
	abstract void line(String s, float x, float y, float height, int color, int layer);
	/** @param which the row whose thing it is, -1 = the thing of the slide */
	abstract void item(int which, float x, float y, float size, int layer);

	/** Turned a little around its own middle. */
	abstract void tilted(float x, float y, float degrees, Runnable what);

	// ---- made from those ----

	final float width(String s, float height) { return Theme.font().width(Theme.fit(s, 9999)) * height / 8f; }
	final void image(String name, Layout.Box b, int layer) { image(name, b.x(), b.y(), b.w(), b.h(), 0, 0, 1, 1, -1, layer); }
	final void fill(float x, float y, float w, float h, int color, int layer) { if (w > 0 && h > 0) image("white", x, y, w, h, 0, 0, 1, 1, color, layer); }

	/** One line in the middle, smaller if it does not fit. Returns its height. */
	final float text(String s, float x, float y, float height, float most, int color, int layer) {
		if (s.isEmpty()) return 0;
		float w = width(s, height), k = Math.min(1, most / Math.max(.001f, w));
		line(s, x, y + height * (1 - k) / 2, height * k, color, layer);
		return height * k;
	}
	/** Starts at x. Returns its width. */
	final float textLeft(String s, float x, float y, float height, float most, int color, int layer) {
		float w = Math.min(most, width(s, height));
		text(s, x + w / 2, y, height, most, color, layer);
		return w;
	}
	final float textRight(String s, float right, float y, float height, float most, int color, int layer) {
		float w = Math.min(most, width(s, height));
		text(s, right - w / 2, y, height, most, color, layer);
		return w;
	}

	/** Up to {@code lines} lines, as large as they fit, in the middle of the box. */
	final void block(String s, Layout.Box b, float most, int lines, int color, int layer) {
		if (s.isEmpty() || b.w() <= 0 || b.h() <= 0) return;
		Layout.Lines l = Layout.lines(s, t -> width(t, 1), b.w(), b.h(), most, lines);
		float y = b.middleY() - l.height() * (l.lines().size() * 1.25f - .25f) / 2;
		for (String line : l.lines()) { line(line, b.middleX(), y, l.height(), color, layer); y += l.height() * 1.25f; }
	}

	/** A picture whose rim keeps its size. @param rim of the picture, 0 to 1 @param edge how wide it is here */
	final void panel(String name, Layout.Box b, float rim, float edge, int layer) {
		float e = Math.min(edge, Math.min(b.w(), b.h()) / 2);
		float[] xs = {b.x(), b.x() + e, b.right() - e, b.right()}, ys = {b.y(), b.y() + e, b.bottom() - e, b.bottom()}, uv = {0, rim, 1 - rim, 1};
		for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) if (xs[i + 1] - xs[i] > .001f && ys[j + 1] - ys[j] > .001f) image(name, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], uv[i], uv[j], uv[i + 1], uv[j + 1], -1, layer);
	}
	/** Side by side, each {@code each} wide, the last one cut. */
	final void tiles(String name, Layout.Box b, float each, int color, int layer) {
		// A whole number of folds looks better than a cut one.
		int n = Math.max(1, Math.round(b.w() / each));
		for (int i = 0; i < n; i++) image(name, b.x() + i * b.w() / n, b.y(), b.w() / n, b.h(), 0, 0, 1, 1, color, layer);
	}
}
