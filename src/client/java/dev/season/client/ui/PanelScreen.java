package dev.season.client.ui;

import net.minecraft.client.gui.GuiGraphics;

/** The menu of a block or a person: a wide walnut panel with a title. */
public abstract class PanelScreen extends SeasonScreen {
	private final int wantW, wantH;

	/** Sizes are wishes; on a small window the panel gets smaller, so lay out with cw and ch. */
	protected PanelScreen(String title, int wantW, int wantH) { super(title); this.wantW = wantW; this.wantH = wantH; }

	@Override protected void place() {
		pw = Math.min(width - 12, wantW);
		ph = Math.min(height - 12, wantH);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		cx = px + 12;
		cy = py + 26;
		cw = pw - 24;
		ch = ph - 38;
	}

	@Override protected void frame(GuiGraphics g, int mouseX, int mouseY) {
		Theme.body(g, px, py, pw, ph, 6);
		Theme.text(g, getTitle().getString(), px + 12, py + 12, pw - 24, Theme.BRASS_LIGHT);
		g.fill(px + 12, py + 22, px + pw - 12, py + 23, Theme.LINE);
	}
}
