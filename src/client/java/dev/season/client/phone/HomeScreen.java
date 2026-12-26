package dev.season.client.phone;

import dev.season.api.Notify;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;

/** The phone's first page: all apps, and below them what happened lately. */
public final class HomeScreen extends AppScreen {
	private static final int CELL_H = 47, ICON = 32;
	private Rows<Notify.Notice> notices;

	private HomeScreen() { super("", "Phone"); }

	public static void open() { Minecraft.getInstance().setScreen(new HomeScreen()); }

	private int columns() { return 4; }
	private int cell() { return cw / columns(); }
	private int appsH() { return (PhoneApps.all().size() + columns() - 1) / columns() * CELL_H; }

	@Override protected void build() {
		int top = cy + appsH() + 12, h = cy + ch - top;
		notices = null;
		if (h < 24) return;
		notices = rows(cx, top, cw, h, 24, (g, n, x, y, w, rh, hot) -> {
			Banners.icon(g, n, x + 4, y + 4);
			Theme.text(g, n.title(), x + 24, y + 3, w - 28, Theme.TEXT);
			Theme.text(g, n.text(), x + 24, y + 13, w - 28, Theme.DIM);
		}, this::read);
		notices.empty = "Nothing new.";
	}

	/** Straight to the app if everything could be read here already. */
	private void read(Notify.Notice n) {
		PhoneApps.App app = PhoneApps.get(n.app());
		int room = cw - 6 - 28;
		if (app != null && font.width(n.text()) <= room && font.width(n.title()) <= room) launch(app); else minecraft.setScreen(new NoticeScreen(n));
	}

	private void launch(PhoneApps.App app) { if (app != null) minecraft.setScreen(app.open().get()); }

	private PhoneApps.App at(double mx, double my) {
		int col = (int) Math.floor((mx - cx) / cell()), row = (int) Math.floor((my - cy) / CELL_H), i = row * columns() + col;
		return mx >= cx && my >= cy && col < columns() && i < PhoneApps.all().size() ? PhoneApps.all().get(i) : null;
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		PhoneApps.App hot = at(mouseX, mouseY);
		int i = 0;
		for (PhoneApps.App app : PhoneApps.all()) {
			int x = cx + i % columns() * cell(), y = cy + i / columns() * CELL_H, ix = x + (cell() - ICON) / 2;
			if (app == hot) Theme.chip(g, ix - 2, y - 2, ICON + 4, ICON + 4, Theme.BRASS);
			g.blit(RenderPipelines.GUI_TEXTURED, app.icon(), ix, y, 0, 0, ICON, ICON, ICON, ICON);
			int n = app.badge().getAsInt();
			if (n > 0) {
				String s = n > 9 ? "9+" : "" + n;
				int bw = Math.max(9, font.width(s) + 4);
				Theme.chip(g, ix + ICON - bw + 3, y - 3, bw, 11, 0xffc8412f);
				g.drawString(font, s, ix + ICON - bw + 3 + (bw - font.width(s) + 1) / 2, y - 1, 0xffffffff, false);
			}
			name(g, app.title(), x + cell() / 2, y + ICON + 3, app == hot ? Theme.TEXT : Theme.DIM);
			i++;
		}
		if (notices != null) { notices.set(Banners.list()); g.fill(cx, cy + appsH() + 6, cx + cw, cy + appsH() + 7, Theme.LINE); }
	}

	/** A long name is drawn smaller instead of being cut. */
	private void name(GuiGraphics g, String s, int middle, int y, int color) {
		int w = font.width(s);
		if (w <= cell()) { Theme.textCenter(g, s, middle, y, cell(), color); return; }
		float scale = (cell() - 1f) / w;
		Theme.big(g, s, Math.round(middle - w * scale / 2), y + Math.round(4 * (1 - scale)), scale, color);
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		PhoneApps.App app = at(e.x(), e.y());
		if (app == null) return false;
		net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
		launch(app);
		return true;
	}
}
