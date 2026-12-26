package dev.season.client.museum;

import dev.season.api.Money;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.museum.Exhibit;
import dev.season.museum.Kinds;
import dev.season.museum.Ledger;
import dev.season.museum.MuseumNet;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Pages that the app and the desk share. */
final class Pages {
	private Pages() {}

	// ---- who found most, and the milestones ----

	private static int split(int w) { return Math.max(140, w * 54 / 100); }

	static Rows<Ledger.Finder> finders(int x, int y, int w, int h) {
		List<Ledger.Finder> list = Live.ledger.finders();
		Rows<Ledger.Finder> rows = new Rows<>(x, y + 14, split(w), h - 14, 30, (g, f, rx, ry, rw, rh, hot) -> {
			int place = list.indexOf(f);
			if (place < 3) Live.picture(g, "medal_" + (place + 1), rx + 4, ry + 7, 16, 16); else Theme.textCenter(g, (place + 1) + ".", rx + 12, ry + 11, 16, Theme.FAINT);
			Live.face(g, f.who(), rx + 26, ry + 7, 16);
			Exhibit best = Exhibit.of(f.best());
			boolean show = best != null && rw >= 165;
			int room = rw - (show ? 76 : 52);
			Theme.text(g, Live.name(f.who()), rx + 49, ry + 5, room, f.who().equals(Live.me()) ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.text(g, f.kinds() + (f.kinds() == 1 ? " find, " : " finds, ") + Money.text(f.pay()), rx + 49, ry + 16, room, Theme.DIM);
			if (show) { Live.picture(g, "velvet", rx + rw - 25, ry + 5, 20, 20); g.renderFakeItem(Live.stack(best), rx + rw - 23, ry + 7); }
		}, null);
		rows.set(list);
		rows.empty = "Nobody has brought anything yet. Whoever comes first gets paid for almost everything.";
		return rows;
	}

	static void milestones(GuiGraphics g, int x, int y, int w, int h) {
		Theme.text(g, "Who found most", x, y + 2, split(w), Theme.BRASS_LIGHT);
		int left = x + split(w) + 8, room = w - split(w) - 8, have = Live.ledger.count(), step = Math.min(40, (h - 14) / Ledger.MILESTONES.size());
		Theme.text(g, "For the whole town", left, y + 2, room, Theme.BRASS_LIGHT);
		int from = 0, top = y + 14;
		for (Ledger.Milestone m : Ledger.MILESTONES) {
			boolean done = have >= m.count();
			Theme.card(g, left, top, room, step - 2, false);
			Live.picture(g, done ? "seal" : "seal_empty", left + 4, top + (step - 18) / 2, 16, 16);
			int used = Theme.textRight(g, Money.text(m.pay()), left + room - 5, top + 5, 60, done ? Theme.FAINT : Theme.GREEN);
			Theme.text(g, m.count() + " finds", left + 25, top + 5, room - used - 36, done ? Theme.AMBER : Theme.TEXT);
			if (step >= 30) {
				if (done) Theme.text(g, "Everybody got it", left + 25, top + 16, room - 30, Theme.FAINT);
				else { Theme.bar(g, left + 25, top + 18, room - 31, 5, (have - from) / (double) (m.count() - from), Theme.BRASS); if (step >= 38) Theme.text(g, have + " of " + m.count(), left + 25, top + 26, room - 30, Theme.FAINT); }
			}
			from = m.count();
			top += step;
		}
	}

	// ---- treasure hunts ----

	static Rows<MuseumNet.Dig> digs(int x, int y, int w, int h) {
		// Whoever hid something reads here where it lies, nobody else does.
		Rows<MuseumNet.Dig> rows = new Rows<>(x, y, w, h, 31, (g, d, rx, ry, rw, rh, hot) -> {
			boolean open = d.finder().isEmpty();
			Live.picture(g, open ? "chest_shut" : "chest_open", rx + 5, ry + 4, 24, 24);
			int things = d.things().size(), side = open ? 84 : Math.max(24, Math.min(things, (rw - 130) / 18) * 18), room = rw - 40 - side - 6;
			Theme.text(g, d.title(), rx + 36, ry + 5, room, Theme.TEXT);
			Theme.text(g, !d.spot().isEmpty() ? "Yours, at " + d.spot() : open ? "Hidden by " + Live.name(d.by()) + " on day " + d.day() : "Found by " + (d.finder().get().equals(Live.me()) ? "you" : Live.name(d.finder().get())) + ", day " + d.foundDay() + (room > 200 ? ", hidden by " + (d.by().equals(Live.me()) ? "you" : Live.name(d.by())) : ""), rx + 36, ry + 17, room, Theme.DIM);
			if (open) { Theme.chip(g, rx + rw - 84, ry + 9, 78, 13, 0xff4a3514); Theme.textCenter(g, "In the ground", rx + rw - 45, ry + 12, 74, Theme.AMBER); return; }
			if (things == 0) Theme.textRight(g, "empty", rx + rw - 6, ry + 11, 40, Theme.FAINT);
			for (int i = 0; i < side / 18 && i < things; i++) {
				ItemStack s = d.things().get(i);
				int ix = rx + rw - side - 3 + i * 18;
				g.fill(ix, ry + 7, ix + 17, ry + 24, 0xff17110d);
				g.renderFakeItem(s, ix + 1, ry + 8);
				g.renderItemDecorations(Theme.font(), s, ix + 1, ry + 8);
			}
		}, null);
		rows.empty = "Nobody has buried anything yet. Craft a treasure chest, put something into it, and it draws a map to it. Sell the map or give it away: whoever digs at the X gets what is inside.";
		return rows;
	}

	// ---- the latest finds ----

	static Rows<MuseumNet.Entry> latest(int x, int y, int w, int h) {
		Rows<MuseumNet.Entry> rows = new Rows<>(x, y, w, h, 26, (g, e, rx, ry, rw, rh, hot) -> {
			Exhibit it = Exhibit.of(e.id());
			if (it == null) return;
			Live.picture(g, "velvet", rx + 3, ry + 3, 20, 20);
			g.renderFakeItem(Live.stack(it), rx + 5, ry + 5);
			int used = Theme.textRight(g, Money.text(e.pay()), rx + rw - 5, ry + 4, 50, Theme.GREEN);
			Theme.text(g, Live.name(it), rx + 28, ry + 4, rw - 38 - used, Theme.TEXT);
			Theme.text(g, Live.name(e.who()) + ", day " + e.day(), rx + 28, ry + 14, rw - 34, Theme.DIM);
		}, null);
		rows.set(Live.state.finds().reversed().stream().limit(40).toList());
		rows.empty = "Nothing here yet. Put any thing on a stand.";
		return rows;
	}

	/** Shown instead of a page until the server has answered. */
	static boolean waiting(GuiGraphics g, int x, int y, int w, int h) {
		if (Live.state != null) return false;
		Theme.textCenter(g, "One moment ...", x + w / 2, y + h / 2 - 4, w, Theme.DIM);
		return true;
	}

	/** The front of the house, with what to do below it. */
	static void house(GuiGraphics g, int x, int y, int w, String title, String text) {
		Live.picture(g, "house", x + (w - 128) / 2, y, 128, 72);
		Theme.textCenter(g, title, x + w / 2, y + 79, w, Theme.BRASS_LIGHT);
		int ty = y + 92;
		for (FormattedCharSequence line : Theme.font().split(FormattedText.of(text), Math.min(w, 250))) { g.drawString(Theme.font(), line, x + (w - Theme.font().width(line)) / 2, ty, Theme.DIM, false); ty += 10; }
	}

	static int all() { return Kinds.all().size(); }
}
