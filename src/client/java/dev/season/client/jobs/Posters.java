package dev.season.client.jobs;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.jobs.PosterBlockEntity.Face;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** The wanted poster on a menu. Where everything goes is measured in pixels of its picture, the same as for {@link PosterRenderer}. */
final class Posters {
	static final Identifier PAPER = Season.id("textures/block/jobs_poster.png");
	/** The paper on the 64x64 picture, and the empty frame for the face on the paper. */
	static final int LEFT = 8, TOP = 2, W = 48, H = 60, FACE_X = 15, FACE_Y = 21, FACE = 18;
	/** Lines of text on the paper: the middle of the line and how high its letters are. */
	static final float NAME_Y = 43.8f, NAME = 4.6f, SUM_Y = 49.6f, SUM = 6, TIME_Y = 55.2f, TIME = 3.2f, WIDTH = 40;
	static final int INK = 0xff3a2413, SOFT = 0xff5f4529, MONEY = 0xff7c2317, STAMP = 0xffb3261a, FADED = 0x90dcc391, OLD = 0xfff0d9ae;

	private Posters() {}

	static String name(Face f) { return f.who().isEmpty() ? "Nobody yet" : f.name(); }
	static String sum(Face f) { return f.who().isEmpty() ? "" : Money.text(f.sum()); }
	static String time(Face f) { return f.who().isEmpty() ? "all friends here" : !f.over() ? "still " + Clock.text(f.left()) : f.by().isEmpty() ? "the hunt is over" : "by " + f.by(); }
	static String stamp(Face f) { return !f.over() ? "" : f.by().isEmpty() ? "GOT AWAY" : "CAUGHT"; }

	static int width(int height) { return height * W / H; }

	static void draw(GuiGraphics g, Face f, int x, int y, int height) {
		float s = height / (float) H;
		int w = width(height);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.fill(2, 3, w + 2, height + 2, 0x60000000);
		g.blit(RenderPipelines.GUI_TEXTURED, PAPER, 0, 0, LEFT, TOP, w, height, W, H, 64, 64);
		int fx = Math.round(FACE_X * s), fy = Math.round(FACE_Y * s), size = Math.round(FACE * s);
		if (f.who().isPresent()) Faces.draw(g, f.who().get(), fx, fy, size, f.over() ? 0xffa8957a : OLD);
		else line(g, "?", w / 2f, fy + size / 2f, size * .7f, size, SOFT);
		line(g, name(f), w / 2f, NAME_Y * s, NAME * s, WIDTH * s, INK);
		line(g, sum(f), w / 2f, SUM_Y * s, SUM * s, WIDTH * s, f.over() ? SOFT : MONEY);
		line(g, time(f), w / 2f, TIME_Y * s, TIME * s, WIDTH * s, INK);
		if (!stamp(f).isEmpty()) {
			g.pose().translate(w / 2f, fy + size / 2f);
			g.pose().rotate(-.22f);
			float h = 7 * s;
			int half = Math.round(19 * s), up = Math.round(h * .8f);
			g.fill(-half, -up, half, up, FADED);
			Theme.outline(g, -half, -up, half * 2, up * 2, STAMP, STAMP, STAMP);
			Theme.outline(g, -half + 1, -up + 1, half * 2 - 2, up * 2 - 2, STAMP, STAMP, STAMP);
			line(g, stamp(f), 0, 0, h, half * 2 - 6, STAMP);
		}
		g.pose().popMatrix();
	}

	/** One line of text around its middle, as high as wanted and smaller if it would be too wide. */
	static void line(GuiGraphics g, String s, float x, float y, float high, float wide, int color) {
		int w = Theme.font().width(s);
		if (w == 0) return;
		// Capital letters of the font are 7 pixels high.
		float scale = Math.min(high / 7, wide / w);
		g.pose().pushMatrix();
		g.pose().translate(x - w * scale / 2, y - 3.5f * scale);
		g.pose().scale(scale, scale);
		g.drawString(Theme.font(), Theme.fit(s, 10_000), 0, 0, color, false);
		g.pose().popMatrix();
	}
}
