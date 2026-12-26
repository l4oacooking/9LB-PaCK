package dev.season.client.concerts;

import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Theme;
import dev.season.concerts.Msg;
import dev.season.concerts.Times;
import dev.season.concerts.Tour;
import net.minecraft.client.gui.GuiGraphics;

/** A new stop of one's tour. */
final class AnnounceScreen extends AppScreen implements Live.Watcher {
	private String name = "", days = "1", hours = "0", length = "20", price = "20", here = "";
	private final int newest;

	AnnounceScreen() { super("concerts", "New stop"); Msg.TourView t = Live.mine(); newest = newest(t); if (t != null) here = t.here(); }

	/** The number of the stop that was announced last; numbers only go up. */
	private static int newest(Msg.TourView t) { return t == null ? 0 : t.stops().stream().mapToInt(Msg.StopView::id).max().orElse(0); }

	@Override protected void back() { minecraft.setScreen(new ConcertsScreen(1)); }
	@Override public void changed() {
		Msg.TourView t = Live.mine();
		// It worked: back to the list, where the new stop is.
		if (t == null || newest(t) > newest) { back(); return; }
		if (!here.equals(t.here())) { here = t.here(); refresh(); }
	}

	private Field put(int x, int y, int w, String hint, String value, java.util.function.Consumer<String> keep) {
		Field f = numberField(x, y, w, 18, hint);
		f.setMaxLength(7);
		f.setValue(value);
		f.setResponder(keep);
		return f;
	}
	private static long number(String s) { try { return Long.parseLong(s); } catch (NumberFormatException e) { return 0; } }
	private long in() { return number(days) * Times.DAY + number(hours) * Times.HOUR; }

	@Override protected void build() {
		Btn b = button(cx + cw - 46, cy + 6, 40, 18, "Here", () -> Live.act(Msg.Do.HERE, 0));
		if (here.isEmpty()) b.kind = Btn.Kind.MAIN;
		Field n = field(cx, cy + 46, cw, 18, "Name, like \"Harbour stage\"", Tour.NAME);
		n.setValue(name);
		n.setResponder(s -> name = s);
		int half = (cw - 6) / 2;
		put(cx, cy + 80, half - 32, "0", days, s -> days = s);
		put(cx + half + 6, cy + 80, half - 36, "0", hours, s -> hours = s);
		put(cx, cy + 126, half - 32, "20", length, s -> length = s);
		put(cx + half + 6, cy + 126, half, "0", price, s -> price = s);
		mainButton(cx, cy + ch - 20, cw, 20, "Announce it", () -> { if (Live.once()) ClientNet.send(new Msg.Announce(name, in(), number(length) * Times.MINUTE, number(price))); }).active = !here.isEmpty();
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Theme.card(g, cx, cy, cw, 30, false);
		Theme.text(g, here.isEmpty() ? "Where is the stage?" : "Stage at " + here, cx + 7, cy + 5, cw - 60, here.isEmpty() ? Theme.AMBER : Theme.GREEN);
		Theme.text(g, here.isEmpty() ? "Stand there and press" : "Guests arrive there", cx + 7, cy + 17, cw - 60, Theme.DIM);
		Theme.text(g, "Name", cx, cy + 36, cw, Theme.DIM);
		int half = (cw - 6) / 2;
		Theme.text(g, "Starts in", cx, cy + 70, cw, Theme.DIM);
		Theme.text(g, "days", cx + half - 28, cy + 85, 30, Theme.TEXT);
		Theme.text(g, "hours", cx + cw - 32, cy + 85, 32, Theme.TEXT);
		Theme.text(g, in() == 0 ? "Right away" : "Game time: that is " + Times.real(in()) + " of play", cx, cy + 102, cw, Theme.FAINT);
		Theme.text(g, "The show runs", cx, cy + 116, half, Theme.DIM);
		Theme.text(g, "min", cx + half - 28, cy + 131, 30, Theme.TEXT);
		Theme.text(g, "Ticket price", cx + half + 6, cy + 116, half, Theme.DIM);
		if (cy + 152 + 32 < cy + ch - 20) Theme.paragraph(g, "The place, time and price stay as they are, because people pay for them. You can cancel, then everybody gets the money back.", cx, cy + 152, cw, Theme.FAINT);
	}
}
