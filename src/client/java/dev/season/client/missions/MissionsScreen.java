package dev.season.client.missions;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.missions.Book;
import dev.season.missions.Kind;
import dev.season.missions.MissionsNet;
import dev.season.missions.Pictures;
import dev.season.missions.Rules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;

/** The app "Missions": the secret one of today, the ones before, and how the key works. */
final class MissionsScreen extends AppScreen {
	private static final int INK_RED = 0xffa8321f, INK_GREEN = 0xff3f6b2a;
	private static int page;
	private boolean sure;
	private String shown = "";
	private Rows<Book.Past> rows;

	MissionsScreen() {
		super("missions", "Secret missions");
		// Whoever has a mission wants to see it first, whatever they looked at the last time.
		if (kind() != null) page = 0;
	}

	private static MissionsNet.State state() { return MissionsClient.state; }
	private static MissionsNet.Task task() { return state().task().orElse(null); }
	private static Kind kind() { return task() == null ? null : Kind.of(task().kind()); }

	/** New state from the server. The buttons only change with the mission, so that a click never hits something else. */
	void changed() {
		String now = task() == null ? "" : task().kind();
		if (rows != null) rows.set(state().past());
		if (now.equals(shown)) return;
		shown = now;
		sure = false;
		// The other two pages stay as they are, and so does the place in the list.
		if (page == 0) refresh();
	}

	@Override protected void build() {
		shown = task() == null ? "" : task().kind();
		int top = tabs(page, n -> { page = n; sure = false; refresh(); }, "Now", "Before", "The key");
		if (page == 0 && kind() != null) {
			int y = cy + ch - 16;
			if (!sure) button(cx, y, cw, 16, "No, thanks", () -> { sure = true; refresh(); });
			else {
				button(cx, y, cw / 2 - 2, 16, "Keep it", () -> { sure = false; refresh(); });
				dangerButton(cx + cw / 2 + 2, y, cw - cw / 2 - 2, 16, "Give it back", () -> { ClientNet.send(new MissionsNet.Refuse(shown)); sure = false; refresh(); });
			}
		}
		if (page == 1) {
			rows = rows(cx, cy + top + 32, cw, ch - top - 32, 25, this::past, null);
			rows.empty = "Nothing yet. The phone tells you when there is a mission for you.";
			rows.set(state().past());
		} else rows = null;
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		int top = cy + 21;
		if (page == 0) { if (kind() != null) file(g, top); else nothing(g, top); }
		else if (page == 1) {
			var s = state();
			int w = (cw - 6) / 4;
			number(g, cx, top, w, "" + s.done(), "done", Theme.GREEN);
			number(g, cx + w + 2, top, w, "" + s.busted(), "busted", Theme.RED);
			number(g, cx + 2 * (w + 2), top, w, "" + s.caught(), "caught", Theme.AMBER);
			number(g, cx + 3 * (w + 2), top, cw - 3 * (w + 2), Money.text(s.earned()), "earned", Theme.TEXT);
		} else key(g, top);
	}

	private static void number(GuiGraphics g, int x, int y, int w, String n, String what, int color) {
		Theme.card(g, x, y, w, 26, false);
		Theme.textCenter(g, n, x + w / 2, y + 5, w - 4, color);
		Theme.textCenter(g, what, x + w / 2, y + 15, w - 4, Theme.DIM);
	}

	private int height(String s, int w) { return font.split(FormattedText.of(s), w).size() * 10; }

	/** Today's mission as a sheet of paper from a secret file. */
	private void file(GuiGraphics g, int top) {
		Kind k = kind();
		MissionsNet.Task t = task();
		int bottom = cy + ch - 20, bars = 28, h = bottom - top - bars, w = cw;
		g.fill(cx + 3, top + 2, cx + w + 1, top + h + 2, 0x60000000);
		Theme.paper(g, cx, top, w, h);
		g.enableScissor(cx, top - 6, cx + w, top + h);
		for (int y = top + 24; y < top + h - 4; y += 10) g.fill(cx + 8, y + 8, cx + w - 8, y + 9, 0x14000000);
		Theme.text(g, "SECRET MISSION", cx + 8, top + 6, w - 60, Theme.INK_SOFT);
		// The title is larger, but never wider than the sheet.
		float big = Math.min(1.5f, (w - 62) / (float) font.width(k.title));
		Theme.big(g, k.title, cx + 8, top + 16, big, Theme.INK);
		int y = top + 33, side = 40;
		// The friend it is about, held by a clip. A mission for any two friends shows the thing it is about.
		int px = cx + w - side - 7, py = top + 9;
		g.fill(px + 1, py + 2, px + side + 1, py + side + 10, 0x40000000);
		g.fill(px, py, px + side, py + side + 9, 0xfffbf5e4);
		g.fill(px + 3, py + 3, px + side - 3, py + side - 3, 0xff4a5a66);
		if (k.others == 1) {
			MissionsClient.face(g, t.friend(), px + 6, py + 6, side - 12);
			float small = Math.min(1, (side - 4) / (float) font.width(t.name()));
			Theme.big(g, t.name(), Math.round(px + (side - font.width(t.name()) * small) / 2), Math.round(py + side + 3 - 4 * small), small, Theme.INK);
		} else {
			thing(g, k, px + 4, py + 4);
			Theme.big(g, "2 friends", px + 4, py + side, .72f, Theme.INK);
		}
		MissionsClient.picture(g, "clip", px + 4, py - 9, 9, 22);
		int narrow = w - side - 22;
		for (var line : font.split(FormattedText.of(k.task(t.name())), narrow)) { g.drawString(font, line, cx + 8, y, Theme.INK, false); y += 10; }
		// The next free line of the sheet below the photo.
		y = Math.max(y, top + 33 + Math.ceilDiv(py + side + 9 - top - 33, 10) * 10);
		if (height(k.tip(t.name()), w - 16) <= top + h - 12 - y) for (var line : font.split(FormattedText.of(k.tip(t.name())), w - 16)) { g.drawString(font, line, cx + 8, y, Theme.INK_SOFT, false); y += 10; }
		// On a large sheet there is room for what it is about.
		if (k.others == 1 && top + h - 16 - y >= 34) thing(g, k, cx + w / 2 - 16, y + (top + h - 16 - y - 32) / 2);
		Theme.text(g, "Pay", cx + 8, top + h - 12, 30, Theme.INK_SOFT);
		Theme.text(g, Money.text(k.pay), cx + 30, top + h - 12, 60, INK_GREEN);
		stamp(g, cx + w - 34, top + h - 13);
		g.disableScissor();

		int by = top + h + 6;
		if (!t.waiting().isEmpty()) { Theme.paragraph(g, t.waiting(), cx + 1, by, cw - 2, Theme.AMBER); return; }
		if (t.planted()) {
			line(g, by, "It has to stay for", Clock.text(t.stay()), 1 - (double) t.stay() / (k.stay * Rules.SECOND), Theme.GREEN);
			return;
		}
		boolean both = t.need() > 0 && t.progress() > 0;
		if (both) {
			int half = cw / 2 - 4;
			small(g, cx, by, half, "Time", Clock.text(t.left()), (double) t.left() / Rules.TIME, Theme.BLUE);
			small(g, cx + cw - half, by, half, "Done", MissionsClient.progress(t), (double) t.progress() / t.need(), Theme.AMBER);
		} else line(g, by, "Time left", Clock.text(t.left()), (double) t.left() / Rules.TIME, t.left() < 3 * Rules.MINUTE ? Theme.RED : Theme.BLUE);
	}

	private static void thing(GuiGraphics g, Kind k, int x, int y) {
		ItemStack picture = Pictures.of(k);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(2, 2);
		g.renderFakeItem(picture, 0, 0);
		g.pose().popMatrix();
	}

	private void line(GuiGraphics g, int y, String what, String value, double full, int color) { small(g, cx, y, cw, what, value, full, color); }

	private void small(GuiGraphics g, int x, int y, int w, String what, String value, double full, int color) {
		int right = Theme.textRight(g, value, x + w - 1, y, w - 24, Theme.TEXT);
		Theme.text(g, what, x + 1, y, w - right - 6, Theme.DIM);
		Theme.bar(g, x, y + 11, w, 4, full, color);
	}

	/** A red rubber stamp, a little crooked. */
	private void stamp(GuiGraphics g, int x, int y) {
		String s = "TOP SECRET";
		int w = font.width(s) + 7;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().rotate(-.14f);
		g.pose().scale(.9f, .9f);
		int c = 0xb0a8321f;
		g.fill(-w / 2, -7, w / 2, -6, c);
		g.fill(-w / 2, 6, w / 2, 7, c);
		g.fill(-w / 2, -6, -w / 2 + 1, 6, c);
		g.fill(w / 2 - 1, -6, w / 2, 6, c);
		g.drawString(font, s, -w / 2 + 4, -4, 0xc0000000 | INK_RED & 0xffffff, false);
		g.pose().popMatrix();
	}

	private void nothing(GuiGraphics g, int top) {
		int mid = top + (cy + ch - top) / 2, y = Math.max(top + 4, mid - 62);
		MissionsClient.picture(g, "envelope", cx + cw / 2 - 36, y, 72, 52);
		Theme.textCenter(g, "No mission right now", cx + cw / 2, y + 60, cw, Theme.TEXT);
		String s = "Every few days the phone has a secret task for one or two of you. Only the one who gets it is told. Do it without being caught and you get paid.";
		int py = y + 74;
		for (var line : font.split(FormattedText.of(s), cw - 16)) { g.drawString(font, line, cx + (cw - font.width(line)) / 2, py, Theme.DIM, false); py += 10; }
	}

	private void key(GuiGraphics g, int top) {
		String name = MissionsClient.key.getTranslatedKeyMessage().getString();
		int kw = Math.max(24, font.width(name) + 14), x = cx + 2;
		// The key as it lies on the keyboard.
		Theme.chip(g, x, top + 1, kw, 24, 0xff0d0906);
		Theme.chip(g, x + 1, top + 2, kw - 2, 22, 0xff8c7a58);
		Theme.chip(g, x + 3, top + 2, kw - 6, 18, Theme.PAPER);
		g.fill(x + 4, top + 2, x + kw - 4, top + 3, 0xffffffff);
		Theme.textCenter(g, name, x + kw / 2, top + 7, kw - 8, Theme.INK);
		int tx = x + kw + 8, tw = cx + cw - tx;
		long rests = MissionsClient.rests();
		Theme.text(g, "The mission key", tx, top + 4, tw, Theme.TEXT);
		Theme.text(g, rests > 0 ? "Rests for " + rests + " s" : "Ready", tx, top + 14, tw, rests > 0 ? Theme.AMBER : Theme.GREEN);
		int y = top + 32;
		y = point(g, y, "Is a friend acting strange? Point at them, not further than 6 blocks, and press it.", Theme.BRASS_LIGHT);
		y = point(g, y, "Right: their mission is over and half of the pay is yours.", Theme.GREEN);
		y = point(g, y, "Wrong: it costs you " + Money.text(Rules.FINE) + ", and the key rests for a minute.", Theme.RED);
		y = point(g, y, "A duck, a sign or a full chest you do not know, near your home sign? Press it on that, too.", Theme.BRASS_LIGHT);
		if (y + 20 < cy + ch) Theme.paragraph(g, "Nobody else sees or hears it. You can change the key in the controls.", cx + 2, y + 2, cw - 4, Theme.FAINT);
	}

	private int point(GuiGraphics g, int y, String s, int color) {
		Theme.chip(g, cx + 3, y + 2, 5, 5, color);
		return y + Theme.paragraph(g, s, cx + 14, y, cw - 16, Theme.TEXT) + 4;
	}

	private void past(GuiGraphics g, Book.Past p, int x, int y, int w, int h, boolean hot) {
		Kind k = Kind.of(p.kind());
		if (k != null) g.renderFakeItem(Pictures.of(k), x + 5, y + 4);
		int right = x + w - 6;
		String end = switch (p.end()) { case DONE -> Money.text(p.money()); case BUSTED -> "Busted"; case LATE -> "Too late"; case REFUSED -> "Given back"; case LOST -> "Found"; case OFF -> "Called off"; };
		int used = Theme.textRight(g, end, right, y + 4, 62, switch (p.end()) { case DONE -> Theme.GREEN; case BUSTED, LOST -> Theme.RED; default -> Theme.DIM; });
		long ago = Math.max(0, state().now() - p.at());
		int below = Theme.textRight(g, ago < Clock.MINUTE ? "just now" : Clock.text(ago), right, y + 14, 70, Theme.FAINT);
		Theme.text(g, k == null ? "Mission" : k.title, x + 26, y + 4, right - used - x - 32, Theme.TEXT);
		Theme.text(g, p.by().isEmpty() ? (k == null || k.others > 1 ? "with friends" : p.friend()) : "by " + p.by(), x + 26, y + 14, right - below - x - 32, Theme.DIM);
	}
}
