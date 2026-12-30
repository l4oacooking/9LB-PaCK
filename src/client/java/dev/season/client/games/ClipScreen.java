package dev.season.client.games;

import dev.season.Season;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Paper on a wooden board with a brass clip: what somebody carries around to look for things. */
abstract class ClipScreen extends PanelScreen {
	private static final Identifier CLIP = Season.id("textures/gui/games/clip.png");
	private static final int CLIP_W = 72, CLIP_H = 28, WOOD = 0xff7d5530;
	static final int GREEN_INK = 0xff4f7a35, RED_INK = 0xff8a3324;

	ClipScreen(String title, int wantW, int wantH) { super(title, wantW, wantH); }

	/** News from the server. */
	abstract void changed();

	@Override protected void place() {
		super.place();
		// Paper on a board: the clip needs room above it.
		py = Math.max(12, (height - ph) / 2 + 6);
		ph = Math.min(ph, height - py - 4);
		cx = px + 16;
		cy = py + 20;
		cw = pw - 32;
		ch = ph - 30;
	}

	@Override protected void frame(GuiGraphics g, int mouseX, int mouseY) {
		g.fill(px + 3, py + 4, px + pw + 3, py + ph + 4, 0x70000000);
		Theme.chip(g, px, py, pw, ph, Theme.WALNUT_DARK);
		Theme.chip(g, px + 1, py + 1, pw - 2, ph - 2, WOOD);
		for (int y = 3; y < ph - 3; y += 3) { int seed = y * 0x9e3779b1; seed ^= seed >>> 15; g.fill(px + 2, py + y, px + pw - 2, py + y + 1, (seed & 3) == 0 ? 0x38301b0d : (seed & 3) == 1 ? 0x20c99058 : 0x18301b0d); }
		g.fill(px + 2, py + 1, px + pw - 2, py + 2, 0xffa87748);
		// Two sheets, the lower one a little askew.
		g.fill(px + 9, py + 10, px + pw - 6, py + ph - 6, 0xffc4b286);
		Theme.paper(g, px + 7, py + 8, pw - 14, ph - 16);
		g.blit(RenderPipelines.GUI_TEXTURED, CLIP, px + (pw - CLIP_W) / 2, py - 11, 0, 0, CLIP_W, CLIP_H, CLIP_W, CLIP_H);
	}

	/** Ticked with a pencil, 12 x 12. */
	static void tick(GuiGraphics g, int x, int y, int color) {
		for (int i = 0; i < 4; i++) g.fill(x + 1 + i, y + 5 + i, x + 3 + i, y + 7 + i, color);
		for (int i = 0; i < 8; i++) g.fill(x + 5 + i, y + 7 - i, x + 7 + i, y + 9 - i, color);
	}
	/** Small boxes beside each other, the first ones filled. */
	static void boxes(GuiGraphics g, int x, int y, int all, int full) {
		for (int n = 0; n < all; n++) { int dx = x + n * 6; g.fill(dx, y, dx + 5, y + 5, 0xff6e5334); g.fill(dx + 1, y + 1, dx + 4, y + 4, n < full ? GREEN_INK : Theme.PAPER); }
	}
}
