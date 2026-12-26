package dev.season.client.concerts;

import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.concerts.Msg;
import dev.season.concerts.PosterBlockEntity;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The poster from close up, with the ticket right beside it. */
final class PosterScreen extends PanelScreen implements Live.Watcher {
	private final BlockPos at;
	private int tour = -1;
	private String built = "";

	PosterScreen(BlockPos at) { super("Concert poster", 280, 236); this.at = at; }

	private PosterBlockEntity poster() { return minecraft.level != null && minecraft.level.getBlockEntity(at) instanceof PosterBlockEntity p ? p : null; }
	private String looks() { Live.Show s = Live.next(tour); return tour + " " + (s == null ? "" : s.stop().id() + " " + s.stop().mine() + s.stop().been() + s.stop().doors(Live.now()) + Live.away() + Live.state.away()); }
	@Override public void changed() { refresh(); }
	@Override public void tick() {
		super.tick();
		PosterBlockEntity p = poster();
		if (p == null || minecraft.player == null || minecraft.player.distanceToSqr(at.getCenter()) > 100) { onClose(); return; }
		if (p.tour() != tour || !built.equals(looks())) refresh();
	}

	private int posterWidth() { return Math.min(96, ch / 2); }

	@Override protected void build() {
		PosterBlockEntity p = poster();
		if (p == null) return;
		tour = p.tour();
		built = looks();
		int x = cx + posterWidth() + 12, w = cx + cw - x, y = cy + ch - 20;
		if (p.owns(Live.me())) {
			List<Msg.TourView> tours = Live.state.tours().stream().filter(Msg.TourView::active).toList();
			int now = -1;
			for (int i = 0; i < tours.size(); i++) if (tours.get(i).id() == tour) now = i;
			int next = now + 1 < tours.size() ? tours.get(now + 1).id() : 0;
			if (!tours.isEmpty()) button(x, cy + ch - 15, w, 15, now < 0 ? "Shows: any" : "Shows: " + tours.get(now).name(), () -> ClientNet.send(new Msg.PosterSet(at, next)));
			y -= 24;
		}
		Live.Show s = Live.next(tour);
		if (s == null || Live.host(s)) return;
		// Back home from here, too.
		if (Live.away() && Live.state.away() == s.stop().id()) { mainButton(x, y, w, 20, "Home", () -> Live.act(Msg.Do.HOME, 0)); return; }
		Msg.StopView v = s.stop();
		if ((v.mine() > 0 || v.been()) && v.doors(Live.now())) { mainButton(x, y, w, 20, "Go", () -> Live.act(Msg.Do.GO, v.id())); y -= 24; }
		if (!Live.sells(s)) return;
		Btn buy = button(x, y, w, 20, v.mine() > 0 ? "One more, " + Live.price(v.price()) : "Buy, " + Live.price(v.price()), () -> { if (Live.once()) Live.buy(v); });
		if (v.mine() == 0 && !v.been()) buy.kind = Btn.Kind.MAIN;
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Live.Show s = Live.next(tour);
		int pw = posterWidth(), x = cx + pw + 12, w = cx + cw - x, y = cy;
		Paper.poster(g, s, cx, cy, pw);
		if (s == null) { Theme.paragraph(g, "Nothing is planned. Announce a concert in the app Concerts and it appears here by itself.", x, y, w, Theme.DIM); return; }
		Msg.StopView v = s.stop();
		Theme.big(g, v.name(), x, y, Math.min(1.5f, w / (float) Math.max(1, Theme.font().width(v.name()))), Theme.TEXT);
		y += 17;
		Theme.text(g, s.tour().name(), x, y, w, Theme.BRASS_LIGHT);
		Theme.text(g, "by " + s.tour().hostName(), x, y + 11, w, Theme.DIM);
		y += 28;
		Theme.text(g, Live.when(v), x, y, w, Live.color(v));
		Theme.text(g, "At " + v.where(), x, y + 12, w, Theme.DIM);
		y += 30;
		if (v.mine() > 0) y += Theme.paragraph(g, v.mine() == 1 ? "You have a ticket." : "You have " + v.mine() + " tickets.", x, y, w, Theme.GREEN) + 2;
		if (Live.host(s)) Theme.paragraph(g, "Your own concert. " + v.sold() + (v.sold() == 1 ? " ticket sold." : " tickets sold."), x, y, w, Theme.DIM);
		else if (y + 40 < cy + ch - 70) Theme.paragraph(g, "With a ticket you get there and back from anywhere.", x, y, w, Theme.FAINT);
	}
}
