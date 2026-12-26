package dev.season.client.contests;

import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import net.minecraft.client.gui.GuiGraphics;

/** The host moves the contest to another stage. */
final class StagesScreen extends AppScreen implements Live.Watcher {
	private final int id;

	StagesScreen(int id) { super(Contests.APP, "On which stage?"); this.id = id; }

	@Override protected void back() { minecraft.setScreen(new ContestPage(id)); }
	@Override public void changed() { if (Live.get(id) == null) back(); else refresh(); }

	@Override protected void build() {
		Msg.View v = Live.get(id);
		if (v == null) return;
		Rows<Msg.StageView> rows = rows(cx, cy, cw, ch, 26, (g, s, x, y, w, h, hot) -> {
			boolean here = s.at().equals(v.stage());
			String busy = here ? "" : Live.state.contests().stream().filter(o -> o.stage().equals(s.at())).map(Msg.View::title).findFirst().orElse("");
			Theme.text(g, s.name(), x + 7, y + 4, w - 14, here ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.text(g, here ? "It takes place here" : busy.isEmpty() ? Live.far(s.at()) : busy + " is on there", x + 7, y + 15, w - 14, busy.isEmpty() ? Theme.DIM : Theme.AMBER);
		}, s -> { ClientNet.send(new Msg.Do(id, s.at())); back(); });
		rows.empty = "There is no stage. Craft a stage plate and put it on yours.";
		rows.set(Live.state.stages());
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {}
}
