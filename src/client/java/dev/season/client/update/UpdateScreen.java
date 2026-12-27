package dev.season.client.update;

import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;

/** "There is a new version": what is new, and two buttons. */
final class UpdateScreen extends PanelScreen {
	private final Screen before;
	private final UpdateClient.Ready ready;

	UpdateScreen(Screen before, UpdateClient.Ready ready) {
		super("9LB PaCK " + ready.pack().version() + " is here", 280, 190);
		this.before = before;
		this.ready = ready;
	}

	private boolean byHand() { return !ready.byHand().isEmpty(); }

	@Override protected void build() {
		int w = (cw - 6) / 2, y = cy + ch - 20;
		mainButton(cx, y, w, 20, byHand() ? "Open the page" : "Update now", () -> { if (byHand()) Util.getPlatform().openUri(UpdateClient.PAGE + "/latest"); else minecraft.stop(); });
		button(cx + w + 6, y, w, 20, "Later", this::onClose);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		String how = byHand() ? ready.byHand() : "The game closes for it. Then press Play again. Or later: it goes in when you stop playing.";
		int foot = cy + ch - 24, lines = font.split(net.minecraft.network.chat.FormattedText.of(how), cw).size() * 10, y = cy + 2;
		for (String s : ready.pack().news()) {
			int tall = font.split(net.minecraft.network.chat.FormattedText.of(s), cw - 10).size() * 10;
			if (y + tall > foot - lines - 4) break;
			g.fill(cx + 1, y + 3, cx + 4, y + 6, Theme.BRASS);
			y += Theme.paragraph(g, s, cx + 10, y, cw - 10, Theme.TEXT) + 3;
		}
		Theme.paragraph(g, how, cx, foot - lines, cw, Theme.DIM);
	}

	@Override public void onClose() { minecraft.setScreen(before); }
	/** In front of the start screen there is no world to see. */
	@Override public boolean isInGameUi() { return false; }
}
