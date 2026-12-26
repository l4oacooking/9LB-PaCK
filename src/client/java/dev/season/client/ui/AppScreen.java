package dev.season.client.ui;

import dev.season.api.Apps;
import dev.season.client.ClientNet;
import dev.season.client.phone.HomeScreen;
import net.minecraft.client.gui.GuiGraphics;

/** One app on the phone. The server is told while it is open ({@code Apps.onOpen}, {@code Apps.viewers}) and sends the state. */
public abstract class AppScreen extends SeasonScreen {
	private final String app;
	private boolean told;

	/** @param app the id the app was registered with */
	protected AppScreen(String app, String title) { super(title); this.app = app; }

	/** The phone lies on its side, for apps with much to show. */
	protected boolean wide() { return false; }

	/** Where the back arrow leads. Change it for pages inside an app. */
	protected void back() { HomeScreen.open(); }

	@Override public void added() { super.added(); if (!told) { told = true; ClientNet.send(new Apps.Looking(app)); } }
	@Override public void removed() { super.removed(); told = false; ClientNet.send(new Apps.Looking("")); }

	@Override protected void place() {
		pw = Math.min(width - 8, wide() ? 380 : 212);
		ph = Math.min(height - 8, wide() ? 236 : 272);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		cx = px + 12;
		cy = py + 32;
		cw = pw - 24;
		ch = ph - 44;
		if (!app.isEmpty()) button(px + 11, py + 11, 16, 15, "<", this::back);
	}

	@Override protected void frame(GuiGraphics g, int mouseX, int mouseY) {
		Theme.body(g, px, py, pw, ph, 7);
		int left = app.isEmpty() ? 12 : 32;
		Theme.text(g, getTitle().getString(), px + left, py + 15, pw - left - 12, Theme.BRASS_LIGHT);
		g.fill(px + 11, py + 28, px + pw - 11, py + 29, Theme.LINE);
	}
}
