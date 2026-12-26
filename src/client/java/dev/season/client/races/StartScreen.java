package dev.season.client.races;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.races.RacesNet;
import dev.season.races.RacesNet.Do;
import dev.season.races.RacesNet.Phase;
import dev.season.races.Time;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** A track: where it goes, who is the fastest, and the buttons to race. */
final class StartScreen extends PanelScreen {
	private RacesNet.View view;
	/** The app, if somebody has come from there. */
	private final Screen from;
	private Rows<RacesNet.Line> list;
	private boolean gathering;

	StartScreen(RacesNet.View view, Screen from) { super(view.name(), 340, 222); this.view = view; this.from = from; }

	boolean shows(UUID track) { return view.track().equals(track); }
	void set(RacesNet.View v) {
		view = v;
		refresh();
		if (!v.say().isEmpty()) say(v.say(), true);
	}
	/** Somebody has joined or left while people gather at the start. */
	void changed() { if (gathering != gathers()) refresh(); }
	private boolean gathers() { return RacesClient.hud.phase() == Phase.GATHER && RacesClient.hud.name().equals(view.name()) && view.here(); }

	private int mapWidth() { return Math.min(130, cw * 2 / 5); }
	private int bottom() { return cy + ch - 34; }

	@Override protected void build() {
		int left = cx + mapWidth() + 8;
		double scroll = list == null ? 0 : list.scroll();
		list = rows(left, cy + 26, cx + cw - left, bottom() - cy - 30, 14, (g, l, x, y, w, h, hot) -> {
			int place = view.best().indexOf(l) + 1;
			Theme.textRight(g, place + "", x + 14, y + 3, 14, RaceHud.medal(place - 1));
			RacesClient.face(g, l.who(), x + 18, y + 3, 8);
			int tw = Theme.textRight(g, Time.text(l.ticks()), x + w - 5, y + 3, 70, l.you() ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.text(g, l.name(), x + 30, y + 3, w - 40 - tw, l.you() ? Theme.BRASS_LIGHT : Theme.DIM);
		}, null);
		list.empty = "Nobody has reached the finish yet. Be the first one!";
		list.set(view.best());
		list.scroll(scroll);
		gathering = gathers();
		if (!view.here()) return;
		int y = cy + ch - 18, half = (cw - 6) / 2;
		if (gathering && RacesClient.hud.in()) {
			button(cx, y, half, 18, "Leave", () -> act(Do.LEAVE));
			mainButton(cx + half + 6, y, half, 18, "Start now", () -> act(Do.NOW)).active = RacesClient.hud.names().size() > 1;
			return;
		}
		boolean can = view.problem().isEmpty() || !view.free() && view.way().size() > 1;
		// The price is on the button, also while the line above it tells something else.
		String cost = view.fee() > 0 ? " for " + Money.text(view.fee()) : "";
		button(cx, y, half, 18, cost.isEmpty() ? "Against the clock" : "Alone" + cost, () -> act(Do.ALONE)).active = can;
		mainButton(cx + half + 6, y, half, 18, gathering ? "Join" + cost : cost.isEmpty() ? "Race together" : "Together" + cost, () -> act(gathering ? Do.JOIN : Do.RACE)).active = can;
	}

	private void act(Do what) {
		ClientNet.send(new RacesNet.Act(what, view.track(), view.fee()));
		// Joining is shown at the top of the screen, there is nothing left to do in here.
		if (what == Do.LEAVE) onClose();
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		String about = "by " + view.builder() + "   " + (view.boats() ? "Boat race" : "On foot") + "   " + view.length() + " m" + (view.laps() > 1 ? "   " + view.laps() + " laps" : "");
		Theme.text(g, about, cx, cy, cw, Theme.DIM);
		int mw = mapWidth(), top = cy + 13;
		TrackMap.draw(g, view.way(), view.round(), view.boats(), cx, top, mw, bottom() - top - 4, -2);
		int left = cx + mw + 8;
		Theme.text(g, "Best times", left, cy + 14, 80, Theme.BRASS_LIGHT);
		if (view.my() > 0) Theme.textRight(g, "You: " + Time.text(view.my()), cx + cw, cy + 14, cx + cw - left - 62, Theme.DIM);
		int y = bottom();
		g.fill(cx, y - 1, cx + cw, y, Theme.LINE);
		if (gathering) {
			String who = String.join(", ", RacesClient.hud.names());
			Theme.text(g, "Begins in " + (RacesClient.ticks() + 19) / 20 + " s: " + who, cx, y + 4, cw, Theme.GREEN);
			return;
		}
		if (!view.here()) {
			var at = view.way().getFirst();
			Theme.text(g, "To race, stand at the start plate at " + at.getX() + ", " + at.getY() + ", " + at.getZ() + ".", cx, y + 5, cw, Theme.DIM);
			Theme.text(g, line(), cx, y + 18, cw, Theme.BRASS_LIGHT);
			return;
		}
		Theme.text(g, !view.problem().isEmpty() ? view.problem() : !view.free() ? "Still closed. Try it out, then open it with the track book." : line(), cx, y + 4, cw, !view.problem().isEmpty() ? Theme.AMBER : !view.free() ? Theme.DIM : view.fee() > 0 ? Theme.BRASS_LIGHT : Theme.DIM);
	}

	private String line() {
		String s = view.fee() > 0 ? "Entry " + Money.text(view.fee()) : "Free";
		if (view.pot() > 0) return s + "   Jackpot " + Money.text(view.pot()) + " for a new best time";
		return view.fee() > 0 ? s + ", the winner gets 80% of it all" : view.runs() == 0 ? "Free to race" : "Free to race, " + view.runs() + (view.runs() == 1 ? " race so far" : " races so far");
	}

	@Override public void onClose() { minecraft.setScreen(from); }
}
