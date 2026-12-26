package dev.season.client.races;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.races.RacesNet;
import dev.season.races.RacesNet.Do;
import dev.season.races.Standing;
import dev.season.races.Time;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** After a race: the own time in big, how it compares, and everybody else. */
final class ResultScreen extends PanelScreen {
	/** @param from the time since the plate before @param apart to the own best run, or null */
	private record Leg(String name, int at, int from, Integer apart) {}

	private final RacesNet.Result r;
	private final List<Leg> legs = new ArrayList<>();

	ResultScreen(RacesNet.Result r) {
		super(r.name(), 300, 206);
		this.r = r;
		for (int i = 0; i < r.splits().size(); i++) {
			int n = i % (r.checkpoints() + 1), lap = i / (r.checkpoints() + 1) + 1;
			boolean laps = r.splits().size() > r.checkpoints() + 1;
			String name = i == r.splits().size() - 1 ? "Finish" : n == r.checkpoints() ? "Line, lap " + lap : (laps ? "Lap " + lap + ", " : "Checkpoint ") + (n + 1);
			legs.add(new Leg(name, r.splits().get(i), r.splits().get(i) - (i == 0 ? 0 : r.splits().get(i - 1)), i < r.old().size() ? r.splits().get(i) - r.old().get(i) : null));
		}
	}

	private int top() { return cy + 42; }

	@Override protected void build() {
		int y = cy + ch - 18, h = y - 5 - top();
		if (r.alone()) {
			Rows<Leg> list = rows(cx, top(), cw, h, 13, (g, l, x, ly, w, lh, hot) -> {
				Theme.text(g, l.name(), x + 6, ly + 3, w / 3, Theme.DIM);
				Theme.textRight(g, Time.text(l.at()), x + w * 3 / 5, ly + 3, 70, Theme.TEXT);
				if (l.apart() != null) Theme.textRight(g, Time.apart(l.apart()), x + w - 6, ly + 3, 60, l.apart() <= 0 ? Theme.GREEN : Theme.RED); else Theme.textRight(g, "+" + Time.text(l.from()), x + w - 6, ly + 3, 60, Theme.FAINT);
			}, null);
			list.empty = "There were no checkpoints on the way.";
			list.set(legs);
		} else {
			Rows<RacesNet.Line> list = rows(cx, top(), cw, h, 15, (g, l, x, ly, w, lh, hot) -> {
				int place = r.order().indexOf(l);
				Theme.textRight(g, place + 1 + "", x + 16, ly + 4, 14, l.ticks() > 0 ? RaceHud.medal(place) : Theme.FAINT);
				RacesClient.face(g, l.who(), x + 21, ly + 3, 9);
				int tw = Theme.textRight(g, l.ticks() > 0 ? Time.text(l.ticks()) : l.note(), x + w - 6, ly + 4, w / 2, l.ticks() > 0 ? Theme.TEXT : Theme.FAINT);
				Theme.text(g, l.name(), x + 35, ly + 4, w - 46 - tw, l.you() ? Theme.BRASS_LIGHT : Theme.DIM);
			}, null);
			list.set(r.order());
		}
		boolean again = r.again() >= 0;
		int half = (cw - 6) / 2;
		button(cx, y, again ? half : cw, 18, "Close", this::onClose);
		if (again) mainButton(cx + half + 6, y, half, 18, r.again() > 0 ? "Again for " + Money.text(r.again()) : "Again", () -> { ClientNet.send(new RacesNet.Act(Do.AGAIN, r.track(), r.again())); onClose(); });
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		boolean there = r.ticks() > 0;
		Theme.big(g, there ? Time.text(r.ticks()) : "No time", cx, cy + 2, 2.4f, there ? Theme.TEXT : Theme.FAINT);
		int right = cx + cw, w = cw / 2 - 10;
		String how = r.record() ? "New best time!" : !there ? "Next time" : r.before() == 0 ? "Your first time here" : r.ticks() < r.before() ? "Your best so far!" : "Your best: " + Time.text(r.before());
		if (r.record()) { RacesClient.picture(g, "cup", right - 26, cy - 2, 26, 26); right -= 32; }
		Theme.textRight(g, how, right, cy + 3, w, r.record() ? Theme.BRASS_LIGHT : r.ticks() < r.before() && there ? Theme.GREEN : Theme.DIM);
		if (there && r.before() > 0) Theme.textRight(g, Time.apart(r.ticks() - r.before()) + " s", right, cy + 14, w, r.ticks() < r.before() ? Theme.GREEN : Theme.RED);
		else if (there && !r.alone()) for (int i = 0; i < r.order().size(); i++) if (r.order().get(i).you()) Theme.textRight(g, Standing.word(i + 1) + " place", right, cy + 14, w, Theme.TEXT);
		if (r.won() > 0) Theme.text(g, "You get " + Money.text(r.won()), cx, cy + 28, cw, Theme.GREEN);
		else Theme.text(g, r.alone() ? "Your time at every plate" : "Who was where", cx, cy + 28, cw, Theme.DIM);
	}
}
