package dev.season.client.contests;

import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Msg;
import dev.season.contests.Script.Beat;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

/** The secret vote. It opens by itself at the bottom of the picture, so that the stage and its screen stay in view. */
final class VoteScreen extends PanelScreen implements Live.Watcher {
	private static final int INK = 0xff3a2413;
	private final int id;
	/** Where one comes from: the host goes back to the remote control. Null if the vote has opened by itself. */
	private final Screen from;
	private Rows<Integer> list;

	VoteScreen(int id, Screen from) { super(title(Live.get(id)), 330, 128); this.id = id; this.from = from; if (Live.get(id) != null) Live.seen(Live.get(id)); }

	@Override public void onClose() { minecraft.setScreen(from != null && Live.get(id) == null ? new ContestsScreen() : from); }

	private static String title(Msg.View v) {
		if (v == null) return "Vote";
		if (v.karaoke()) return "How was " + (v.round() < v.singers().size() ? v.singers().get(v.round()).name() : "it") + "?";
		return v.round() < v.categories().size() ? "Vote: " + v.categories().get(v.round()).name() : "Vote";
	}

	@Override protected void place() {
		super.place();
		Msg.View v = Live.get(id);
		int want = v == null || v.karaoke() ? 92 : Math.min(38 + 12 + Math.max(1, v.candidates().size()) * 26, Math.max(128, height * 45 / 100));
		ph = Math.min(height - 12, want);
		py = height - ph - 8;
		cy = py + 26;
		ch = ph - 38;
	}

	@Override public void changed() {
		Msg.View v = Live.get(id);
		if (v == null || v.beat() != Beat.VOTE || v.mayVote() == 0) { onClose(); return; }
		double at = list == null ? 0 : list.scroll();
		refresh();
		if (list != null) list.scroll(at);
	}

	@Override protected void build() {
		Msg.View v = Live.get(id);
		list = null;
		if (v == null || v.karaoke()) return;
		list = rows(cx, cy, cw, ch - 11, 24, this::candidate, i -> {
			if (v.candidates().get(i).own()) say("Not for yourself!", true); else Live.act(v, Msg.Act.VOTE, i, "");
		});
		list.set(IntStream.range(0, v.candidates().size()).boxed().toList());
	}

	private void candidate(GuiGraphics g, int i, int x, int y, int w, int h, boolean hot) {
		Msg.View v = Live.get(id);
		if (v == null || i >= v.candidates().size()) return;
		Msg.EntryView e = v.candidates().get(i);
		boolean mine = v.vote() == i, thing = v.round() < v.categories().size() && v.categories().get(v.round()).mode() == Mode.THING;
		if (mine) Theme.outline(g, x, y, w, h, Theme.BRASS_LIGHT, Theme.BRASS_LIGHT, Theme.BRASS);
		Theme.chip(g, x + 5, y + 6, 13, 12, e.own() ? Theme.LINE : Theme.BRASS);
		Theme.textCenter(g, "" + (i + 1), x + 12, y + 8, 12, e.own() ? Theme.FAINT : INK);
		if (e.thing().isEmpty()) Live.face(g, e.who(), x + 24, y + 5, 14); else g.renderItem(e.thing(), x + 23, y + 4);
		int r = mine ? Theme.textRight(g, "Your vote", x + w - 6, y + 8, 60, Theme.GREEN) : e.own() ? Theme.textRight(g, "That is you", x + w - 6, y + 8, 60, Theme.FAINT) : 0;
		String big = thing && !e.text().isEmpty() ? e.text() : e.name(), small = thing ? e.text().isEmpty() ? "" : "by " + e.name() : e.text();
		Theme.text(g, big, x + 45, y + (small.isEmpty() ? 8 : 3), w - 54 - r, e.own() ? Theme.DIM : Theme.TEXT);
		Theme.text(g, small, x + 45, y + 13, w - 54 - r, Theme.DIM);
	}

	// ---- points for a song ----

	private int cardW() { return Math.min(26, (cw - 18) / 10); }
	private int cardH() { return Math.min(ch - 14, cardW() * 4 / 3 + 2); }
	private int cardX(int i) { int w = cardW(); return cx + (cw - 10 * w - 18) / 2 + i * (w + 2); }
	private int card(double mx, double my) {
		for (int i = 0; i < 10; i++) if (mx >= cardX(i) && mx < cardX(i) + cardW() + 2 && my >= cy + 1 && my < cy + 6 + cardH()) return i;
		return -1;
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Msg.View v = Live.get(id);
		if (v == null) return;
		int left = Live.left(v);
		Theme.textRight(g, left / 20 + 1 + " s", px + pw - 12, py + 12, 40, left < 200 ? Theme.AMBER : Theme.DIM);
		int y = cy + ch - 9;
		String line = v.mayVote() == 2 ? "Secret. You can still change it." : "Nobody sees what you choose.";
		Theme.text(g, line, cx + 1, y + 1, cw - 118, v.mayVote() == 2 ? Theme.GREEN : Theme.DIM);
		Theme.textRight(g, v.voted() + " of " + v.voters() + " have voted", cx + cw - 1, y + 1, 112, Theme.DIM);
		if (!v.karaoke()) return;
		int hot = card(mx, my), w = cardW(), h = cardH();
		for (int i = 0; i < 10; i++) {
			boolean mine = v.vote() == i + 1;
			int x = cardX(i), cardY = cy + 5 - (mine ? 4 : i == hot ? 2 : 0);
			g.fill(x + 1, cardY + 2, x + w + 1, cardY + h + 1, 0x60000000);
			Theme.paper(g, x, cardY, w, h);
			if (mine) Theme.outline(g, x - 1, cardY - 1, w + 2, h + 2, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
			String s = "" + (i + 1);
			float k = i == 9 ? w < 22 ? 1.2f : 1.5f : w < 22 ? 1.5f : 2;
			Theme.big(g, s, Math.round(x + (w - Theme.font().width(s) * k) / 2 + k / 2), Math.round(cardY + (h - 7 * k) / 2), k, mine ? 0xff8a2f1c : i == hot ? 0xff6e3a18 : INK);
		}
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		Msg.View v = Live.get(id);
		int i = v != null && v.karaoke() ? card(e.x(), e.y()) : -1;
		if (i < 0) return super.mouseClicked(e, twice);
		AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
		Live.act(v, Msg.Act.VOTE, i + 1, "");
		return true;
	}
	/** The stage must stay bright. */
	@Override public void renderTransparentBackground(GuiGraphics g) {}
	@Override public void tick() { super.tick(); Msg.View v = Live.get(id); if (v == null || v.beat() != Beat.VOTE) onClose(); }
}
