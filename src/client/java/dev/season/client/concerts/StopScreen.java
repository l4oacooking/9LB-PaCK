package dev.season.client.concerts;

import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Theme;
import dev.season.concerts.Msg;
import dev.season.concerts.Times;
import dev.season.concerts.Tour;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** One concert: its ticket and the one button that matters right now. */
final class StopScreen extends AppScreen implements Live.Watcher {
	private final int stop;
	private final Supplier<Screen> from;
	private boolean sure;
	private String built = "";
	/** Where the buttons begin; on a small window what does not fit above them is left out. */
	private int floor;

	StopScreen(int stop, Supplier<Screen> from) { super("concerts", "Concert"); this.stop = stop; this.from = from; }

	@Override protected void back() { minecraft.setScreen(from.get()); }
	@Override public void changed() { refresh(); }

	/** Everything the buttons depend on, so they are built again when time makes a difference. */
	private String looks(Live.Show s) { return s == null ? "" : s.stop().state() + " " + s.stop().doors(Live.now()) + s.stop().mine() + s.stop().been() + Live.away() + Live.state.away(); }

	@Override protected void build() {
		Live.Show s = Live.show(stop);
		built = looks(s);
		floor = cy + ch;
		if (s == null) return;
		Msg.StopView v = s.stop();
		int y = cy + ch - 20;
		if (v.open() || Live.away() && Live.state.away() == stop) floor = y - 4;
		if (Live.away() && Live.state.away() == stop) { mainButton(cx, y, cw, 20, "Home", () -> Live.act(Msg.Do.HOME, 0)); return; }
		if (!v.open()) return;
		if (Live.host(s)) {
			boolean on = v.state() == Tour.State.ON;
			dangerButton(cx, y, cw, 20, sure ? "Really? Click again" : on ? "End the show" : "Cancel this concert", () -> { if (!Live.once()) return; if (sure) Live.act(on ? Msg.Do.END : Msg.Do.CANCEL, stop); sure = !sure; refresh(); });
			return;
		}
		boolean holder = v.mine() > 0 || v.been(), doors = v.doors(Live.now());
		if (holder && doors) { mainButton(cx, y, cw, 20, "Go to the concert", () -> Live.act(Msg.Do.GO, stop)); y -= 24; floor = y - 4; }
		if (!Live.sells(s)) return;
		Btn buy = button(cx, y, cw, 20, v.mine() > 0 ? "Buy one more, " + Live.price(v.price()) : "Buy a ticket, " + Live.price(v.price()), () -> { if (Live.once()) Live.buy(v); });
		if (!holder) buy.kind = Btn.Kind.MAIN;
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Live.Show s = Live.show(stop);
		if (!built.equals(looks(s))) { sure = false; refresh(); }
		if (s == null) { Theme.paragraph(g, "This concert was long ago.", cx, cy + 20, cw, Theme.DIM); return; }
		Msg.StopView v = s.stop();
		boolean torn = v.been() && v.mine() == 0;
		Paper.ticket(g, s, cx + (cw - (torn ? Paper.STUB : Paper.TICKET_W)) / 2, cy + 2, torn, v.mine() > 0 ? v.mine() == 1 ? "yours" : v.mine() + " yours" : "No. " + (v.sold() + 1));
		int y = cy + 76;
		Theme.big(g, Live.when(v), cx, y, 1.5f, Live.color(v));
		y += 18;
		String how = switch (v.state()) {
			case ON -> { long left = v.begun() + v.length() - Live.now(); yield left > 0 ? "Still on for " + Times.real(left) + "." : "Coming to an end."; }
			case PLANNED -> v.at() > Live.now() ? "That is " + Times.real(v.at() - Live.now()) + " of play. The show runs " + Times.real(v.length()) + "." : "It begins when " + s.tour().hostName() + " is on stage. If that takes too long, you get your money back.";
			case OVER -> "Thanks for coming.";
			case CANCELLED -> "Everybody has their money back.";
		};
		y += Theme.paragraph(g, how, cx, y, cw, Theme.DIM) + 6;
		line(g, y, "Place", v.where()); y += 13;
		line(g, y, "Price", Live.price(v.price())); y += 13;
		line(g, y, "Tickets sold", "" + v.sold()); y += 13;
		if (Live.host(s)) { line(g, y, v.state() == Tour.State.PLANNED ? "Waiting for you" : "You earned", dev.season.api.Money.text(v.state() == Tour.State.CANCELLED ? 0 : v.income())); y += 13; }
		String hint = !v.open() ? "" : Live.host(s) ? v.state() == Tour.State.PLANNED ? "Be on stage in time. The show and your pay begin when you are there." : "Your guests can still buy tickets."
			: Live.away() && Live.state.away() == stop ? "\"Home\" brings you back to exactly where you were."
			: v.mine() > 0 || v.been() ? v.doors(Live.now()) ? "Stand still and press \"Go\". \"Home\" brings you back later." : "Keep your ticket. From the start on you can press \"Go\" here." : "";
		if (y + 26 < floor) Theme.paragraph(g, hint, cx, y + 4, cw, Theme.FAINT);
	}
	private void line(GuiGraphics g, int y, String what, String value) {
		if (y + 9 > floor) return;
		int w = Theme.textRight(g, value, cx + cw, y, cw - 60, Theme.TEXT);
		Theme.text(g, what, cx, y, cw - w - 6, Theme.DIM);
	}
}
