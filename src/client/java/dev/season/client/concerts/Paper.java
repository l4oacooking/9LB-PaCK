package dev.season.client.concerts;

import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.concerts.Tour;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Draws posters and tickets in menus. The same poster pictures hang on the walls. */
final class Paper {
	/** Size of a poster picture. The lower part, from {@link #TEXT}, is empty for the date. */
	static final int W = 32, H = 64, TEXT = 41;
	/** Size of a ticket, and where it is torn. */
	static final int TICKET_W = 184, TICKET_H = 64, STUB = 136;
	/** Colours for text on each poster: title, then the rest. */
	static final int[] TITLE = {0xffffe08a, 0xff3a1f14, 0xff7df0ff, 0xfffff0c8}, SMALL = {0xffd9c7e8, 0xff7a4a2a, 0xffff9ae0, 0xffffc9a0};

	private Paper() {}

	static Identifier poster(int design) { return Season.id("textures/entity/concerts/poster_" + Math.floorMod(design, Tour.DESIGNS) + ".png"); }

	/** Text on a middle line that gets smaller until it fits. */
	static void center(GuiGraphics g, String s, float middle, float y, float max, float scale, int color) {
		var line = Theme.fit(s, 10000);
		int w = Theme.font().width(line);
		float k = Math.min(scale, max / Math.max(1, w));
		g.pose().pushMatrix();
		g.pose().translate(middle - w * k / 2, y + (scale - k) * 4);
		g.pose().scale(k, k);
		g.drawString(Theme.font(), line, 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** Text that starts at x and gets a little smaller before it is cut. */
	private static void left(GuiGraphics g, String s, int x, int y, int max, int color) {
		float k = Math.clamp(max / (float) Math.max(1, Theme.font().width(s)), .7f, 1f);
		g.pose().pushMatrix();
		g.pose().translate(x, y + (1 - k) * 4);
		g.pose().scale(k, k);
		Theme.text(g, s, 0, 0, (int) (max / k), color);
		g.pose().popMatrix();
	}

	static void picture(GuiGraphics g, int design, int x, int y, int w, int h) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xff0d0906);
		g.blit(RenderPipelines.GUI_TEXTURED, poster(design), x, y, 0, 0, w, h, W, H, W, H);
	}

	/** A whole poster. @param show null = no concert planned */
	static void poster(GuiGraphics g, Live.Show show, int x, int y, int w) {
		int d = show == null ? 0 : Math.floorMod(show.tour().design(), Tour.DESIGNS), h = w * 2;
		float k = w / 96f, mid = x + w / 2f, top = y + h * TEXT / (float) H;
		g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x70000000);
		picture(g, d, x, y, w, h);
		if (show == null) {
			center(g, "Coming soon", mid, top + 14 * k, w - 8 * k, k * 1.2f, TITLE[d]);
			center(g, "No concert planned yet", mid, top + 32 * k, w - 8 * k, k, SMALL[d]);
			return;
		}
		center(g, show.tour().name(), mid, top + 3 * k, w - 8 * k, k * 1.4f, TITLE[d]);
		center(g, "by " + show.tour().hostName(), mid, top + 17 * k, w - 12 * k, k * .8f, SMALL[d]);
		center(g, show.stop().name(), mid, top + 28 * k, w - 8 * k, k, TITLE[d]);
		center(g, Live.when(show.stop()), mid, top + 40 * k, w - 8 * k, k, SMALL[d]);
		center(g, Live.price(show.stop().price()), mid, top + 52 * k, w - 8 * k, k * 1.2f, TITLE[d]);
	}

	/** A ticket. The right part is missing when it has been used. */
	static void ticket(GuiGraphics g, Live.Show show, int x, int y, boolean torn, String number) {
		int d = Math.floorMod(show.tour().design(), Tour.DESIGNS), w = torn ? STUB : TICKET_W;
		Identifier picture = Live.picture("ticket_" + d);
		g.blit(RenderPipelines.GUI_TEXTURED, picture, x + 2, y + 3, 0, 0, w, TICKET_H, w, TICKET_H, TICKET_W, TICKET_H, 0x50000000);
		g.blit(RenderPipelines.GUI_TEXTURED, picture, x, y, 0, 0, w, TICKET_H, w, TICKET_H, TICKET_W, TICKET_H);
		int left = x + 40, wide = STUB - 40 - 8;
		left(g, show.tour().name(), left, y + 9, wide, Theme.INK);
		left(g, "live: " + show.tour().hostName(), left, y + 20, wide, Theme.INK_SOFT);
		g.fill(left, y + 31, left + wide, y + 32, 0x603a2413);
		left(g, show.stop().name(), left, y + 36, wide, 0xff8a2c1c);
		left(g, show.stop().where(), left, y + 47, wide, Theme.INK_SOFT);
		if (torn) return;
		int mid = x + (STUB + TICKET_W) / 2 + 1;
		center(g, "ADMIT", mid, y + 9, 36, .8f, Theme.INK_SOFT);
		center(g, "ONE", mid, y + 17, 36, 1.2f, Theme.INK);
		center(g, number, mid, y + 33, 36, 1, 0xff8a2c1c);
		center(g, Live.price(show.stop().price()), mid, y + 47, 36, 1, Theme.INK);
	}
}
