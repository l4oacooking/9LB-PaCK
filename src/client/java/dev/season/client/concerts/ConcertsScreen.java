package dev.season.client.concerts;

import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.concerts.Msg;
import dev.season.concerts.Times;
import dev.season.concerts.Tour;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

/** The app: what is coming up, one's own tour, and packed stages. */
final class ConcertsScreen extends AppScreen implements Live.Watcher {
	private int tab;
	private String name;
	private int design = -1;
	private Rows<Live.Show> shows;
	private Rows<Msg.LoadView> loads;
	private Field field;
	private int top, designsY, thumb;
	private boolean hadTour, wasAway;
	private double scroll;

	ConcertsScreen() { this(0); }
	ConcertsScreen(int tab) { super("concerts", "Concerts"); this.tab = tab; }

	@Override public void changed() {
		// Building again would throw the cursor out of a name that is being typed.
		if (field != null && hadTour == (Live.mine() != null) && wasAway == Live.away()) return;
		if (shows != null) scroll = shows.scroll();
		refresh();
	}

	@Override protected void build() {
		int t = tabs(tab, n -> { tab = n; scroll = 0; refresh(); }, "Concerts", "My tour", "Truck");
		shows = null; loads = null; field = null;
		top = cy + t;
		Msg.TourView mine = Live.mine();
		hadTour = mine != null;
		wasAway = Live.away();
		int bottom = cy + ch;
		if (tab == 0) {
			if (wasAway) { mainButton(cx + cw - 50, top + 6, 44, 18, "Home", () -> Live.act(Msg.Do.HOME, 0)); top += 34; }
			shows = rows(cx, top, cw, bottom - top, 42, this::row, s -> minecraft.setScreen(new StopScreen(s.stop().id(), () -> new ConcertsScreen(0))));
			shows.empty = "No concerts yet. Plan your own under \"My tour\": give it a name, stand on the stage and announce it.";
			fill();
			shows.scroll(scroll);
		} else if (tab == 1 && mine == null) {
			if (name == null) name = "";
			if (design < 0) design = 0;
			field = field(cx, top + 34, cw, 18, "Name of the tour", Tour.NAME);
			field.setValue(name);
			field.setResponder(s -> name = s);
			designsY = top + 72;
			thumb = Math.min(40, (bottom - 24 - designsY) / 2);
			mainButton(cx, bottom - 20, cw, 20, "Start the tour", this::start);
		} else if (tab == 1) {
			shows = rows(cx, top + 50, cw, bottom - 24 - top - 50, 30, this::mine, s -> minecraft.setScreen(new StopScreen(s.stop().id(), () -> new ConcertsScreen(1))));
			shows.empty = "No stops yet. Go to the place where you want to play and add it.";
			fill();
			long used = mine.stops().stream().filter(s -> s.state() != Tour.State.CANCELLED).count();
			var add = mainButton(cx, bottom - 20, cw, 20, used >= Tour.STOPS ? "5 stops are a full tour" : "Add a stop", () -> minecraft.setScreen(new AnnounceScreen()));
			add.active = used < Tour.STOPS;
			// With nothing ahead it can be ended, so that another tour can begin.
			if (!mine.ahead()) dangerButton(cx + cw - 46, top + 14, 46, 15, "End it", () -> { if (Live.once()) Live.act(Msg.Do.DROP, 0); });
			button(cx + cw - 46, top + 31, 46, 15, "Poster", () -> ClientNet.send(new Msg.Act(Msg.Do.NAME, 0, (mine.design() + 1) % Tour.DESIGNS, mine.name())));
		} else {
			loads = rows(cx, top + 36, cw, bottom - top - 36, 40, this::load, l -> { if (!l.carried() && !l.busy()) ClientNet.send(new Msg.LoadAsk(l.id(), true)); });
			loads.empty = "Nothing is packed. Craft a tour truck, take it into your hand and right-click two corners around your stage.";
			fill();
		}
	}

	private void start() { if (Live.once()) ClientNet.send(new Msg.Act(Msg.Do.NAME, 0, design, name)); }

	private void fill() {
		if (loads != null) loads.set(Live.state.loads());
		if (shows != null && tab == 0) shows.set(Live.shows().stream().sorted(Comparator.comparing((Live.Show s) -> !s.stop().open()).thenComparingLong(s -> s.stop().open() ? s.stop().at() : -s.stop().at())).toList());
		if (shows != null && tab == 1 && Live.mine() != null) shows.set(Live.mine().stops().stream().map(s -> new Live.Show(Live.mine(), s)).toList());
	}

	private void row(GuiGraphics g, Live.Show s, int x, int y, int w, int h, boolean hot) {
		Msg.StopView v = s.stop();
		Paper.picture(g, s.tour().design(), x + 5, y + 4, 17, 34);
		int left = x + 28, right = x + w - 6;
		Theme.text(g, v.name(), left, y + 5, w - 34, v.open() ? Theme.TEXT : Theme.DIM);
		Theme.text(g, s.tour().name() + ", " + s.tour().hostName(), left, y + 17, w - 34, Theme.DIM);
		String tag = v.mine() > 0 ? v.mine() == 1 ? "Ticket" : v.mine() + " tickets" : v.been() ? "Was there" : Live.host(s) ? "Yours" : v.open() ? Live.price(v.price()) : "";
		int tw = Theme.textRight(g, tag, right, y + 29, 60, v.mine() > 0 ? Theme.BRASS_LIGHT : Theme.TEXT);
		Theme.text(g, Live.when(v), left, y + 29, w - 40 - tw, Live.color(v));
	}
	private void mine(GuiGraphics g, Live.Show s, int x, int y, int w, int h, boolean hot) {
		Msg.StopView v = s.stop();
		int tw = Theme.textRight(g, Live.when(v), x + w - 6, y + 5, 80, Live.color(v));
		Theme.text(g, v.name(), x + 6, y + 5, w - 18 - tw, v.open() ? Theme.TEXT : Theme.DIM);
		int mw = Theme.textRight(g, dev.season.api.Money.text(v.income()), x + w - 6, y + 17, 70, v.state() == Tour.State.CANCELLED ? Theme.FAINT : v.state() == Tour.State.PLANNED ? Theme.DIM : Theme.GREEN);
		Theme.text(g, v.sold() + (v.sold() == 1 ? " ticket" : " tickets") + ", at " + v.where(), x + 6, y + 17, w - 18 - mw, Theme.DIM);
	}
	private void load(GuiGraphics g, Msg.LoadView l, int x, int y, int w, int h, boolean hot) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, Live.picture("crate"), x + 5, y + 8, 0, 0, 24, 24, 24, 24, 24, 24);
		Theme.text(g, l.name(), x + 35, y + 5, w - 41, Theme.TEXT);
		Theme.text(g, l.blocks() + " blocks, " + l.size(), x + 35, y + 17, w - 41, Theme.DIM);
		Theme.text(g, l.busy() ? "Being tied down..." : l.carried() ? "In the truck you carry" : "Lost? Bring an empty truck", x + 35, y + 29, w - 41, l.busy() ? Theme.FAINT : l.carried() ? Theme.GREEN : Theme.AMBER);
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Msg.TourView mine = Live.mine();
		if (wasAway != Live.away() || hadTour != (mine != null)) { refresh(); return; }
		if (tab == 0 && wasAway) {
			Theme.card(g, cx, top - 34, cw, 30, false);
			Theme.text(g, "You are at " + Live.state.stage(), cx + 7, top - 29, cw - 64, Theme.TEXT);
			long left = Live.state.until() - Live.now();
			Theme.text(g, Live.state.until() == Long.MAX_VALUE ? "\"Home\" works any time" : "Home closes in " + Times.until(left), cx + 7, top - 17, cw - 64, Live.state.until() == Long.MAX_VALUE ? Theme.DIM : Theme.AMBER);
		} else if (tab == 1 && mine == null) {
			Theme.paragraph(g, "Play up to 5 concerts and sell tickets. You get the money when you are on stage.", cx, top, cw, Theme.DIM);
			Theme.text(g, "Poster", cx, designsY - 12, cw, Theme.DIM);
			for (int i = 0; i < Tour.DESIGNS; i++) {
				int x = designX(i);
				if (i == design) Theme.outline(g, x - 3, designsY - 3, thumb + 6, thumb * 2 + 6, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
				Paper.picture(g, i, x, designsY, thumb, thumb * 2);
			}
		} else if (tab == 1) {
			Paper.picture(g, mine.design(), cx + 1, top + 1, 21, 42);
			Theme.big(g, mine.name(), cx + 30, top + 2, Math.min(1.4f, (cw - 32) / (float) Math.max(1, Theme.font().width(mine.name()))), Theme.BRASS_LIGHT);
			long stops = mine.stops().stream().filter(Msg.StopView::open).count();
			Theme.text(g, stops == 0 ? "Nothing planned" : stops + (stops == 1 ? " concert" : " concerts") + " to come", cx + 30, top + 17, cw - 80, Theme.DIM);
			int sold = mine.stops().stream().mapToInt(Msg.StopView::sold).sum();
			Theme.text(g, sold + (sold == 1 ? " ticket sold" : " tickets sold"), cx + 30, top + 31, cw - 82, Theme.DIM);
		} else if (tab == 2) Theme.paragraph(g, "The tour truck packs a stage with everything in it and unfolds it somewhere else.", cx, top, cw, Theme.DIM);
	}
	private int designX(int i) { int gap = (cw - Tour.DESIGNS * thumb) / Tour.DESIGNS; return cx + gap / 2 + i * (thumb + gap); }

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (tab == 1 && !hadTour) for (int i = 0; i < Tour.DESIGNS; i++) if (e.x() >= designX(i) && e.x() < designX(i) + thumb && e.y() >= designsY && e.y() < designsY + thumb * 2) { design = i; return true; }
		return super.mouseClicked(e, twice);
	}
	@Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
		if (field != null && field.isFocused() && e.isConfirmation()) { start(); return true; }
		return super.keyPressed(e);
	}
}
