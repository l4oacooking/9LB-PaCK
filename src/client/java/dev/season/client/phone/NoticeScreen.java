package dev.season.client.phone;

import dev.season.api.Notify;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** One notification with its whole text. */
final class NoticeScreen extends AppScreen {
	private final Notify.Notice notice;

	NoticeScreen(Notify.Notice notice) { super("", "Phone"); this.notice = notice; }

	@Override protected void build() {
		PhoneApps.App app = PhoneApps.get(notice.app());
		int half = (cw - 4) / 2;
		button(cx, cy + ch - 18, app == null ? cw : half, 18, "Back", this::back);
		if (app != null) mainButton(cx + half + 4, cy + ch - 18, cw - half - 4, 18, app.title(), () -> minecraft.setScreen(app.open().get()));
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Theme.card(g, cx, cy, cw, ch - 24, false);
		Banners.icon(g, notice, cx + 6, cy + 7);
		int y = cy + 7 + Math.max(18, Theme.paragraph(g, notice.title(), cx + 28, cy + 11, cw - 36, Theme.TEXT) + 8);
		g.fill(cx + 6, y, cx + cw - 6, y + 1, Theme.LINE);
		Theme.paragraph(g, notice.text(), cx + 8, y + 7, cw - 16, Theme.DIM);
	}
}
