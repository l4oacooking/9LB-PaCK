package dev.season.client.contests;

import dev.season.api.Money;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import dev.season.contests.Script.Beat;
import dev.season.contests.Tally;
import dev.season.contests.Words;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

/** One contest: taking part before the show, and the host's remote control while it runs. */
final class ContestPage extends AppScreen implements Live.Watcher {
	private final int id;
	private Rows<?> list;
	private double scroll;
	private String song;
	private Field typing;
	/** What cannot be undone needs two clicks: "Call off" was pressed once, or this singer was clicked once, at that moment. */
	private boolean sure;
	private UUID out;
	private long asked;
	private Btn off;
	private String was = "";
	private int listTop, listBottom;
	/** Room for the head of the page before the show: who, what for, and where. */
	private static final int HEAD = 37;

	ContestPage(int id) { super(Contests.APP, Live.get(id) == null ? "Contest" : Live.get(id).title()); this.id = id; }

	@Override protected void back() { minecraft.setScreen(new ContestsScreen()); }

	/** What decides which buttons there are. */
	private static String shape(Msg.View v) { return v.beat() + "/" + v.round() + "/" + v.next() + v.back() + v.mayVote() + v.host() + v.hostHere() + v.singers().stream().anyMatch(s -> s.who().equals(Live.me())); }

	@Override public void changed() {
		Msg.View v = Live.get(id);
		if (v == null) { minecraft.setScreen(new ContestsScreen()); Live.say("The contest is over", false); return; }
		if (list != null) scroll = list.scroll();
		if (typing != null && typing.isFocused() && shape(v).equals(was)) { fill(v); return; }
		refresh();
	}

	@SuppressWarnings("unchecked") private void fill(Msg.View v) {
		if (list == null) return;
		if (v.karaoke()) ((Rows<Msg.SingerView>) list).set(v.singers()); else ((Rows<Msg.CategoryView>) list).set(v.categories());
		list.scroll(scroll);
	}

	@Override protected void build() {
		Msg.View v = Live.get(id);
		list = null;
		typing = null;
		off = null;
		if (v == null) return;
		was = shape(v);
		if (v.on()) { running(v); return; }
		boolean host = Live.host(v);
		int y = cy + ch;
		if (host) {
			mainButton(cx, y -= 18, cw, 18, "Start the show", () -> Live.next(v));
			y -= 18;
			int n = v.karaoke() ? 2 : 3, third = (cw - (n - 1) * 2) / n;
			offButton(v, cx, y, third);
			button(cx + third + 2, y, v.karaoke() ? cw - third - 2 : third, 15, "Stage", () -> minecraft.setScreen(new StagesScreen(id)));
			if (!v.karaoke()) button(cx + 2 * third + 4, y, cw - 2 * third - 4, 15, "Category", () -> minecraft.setScreen(new CategoryScreen(id)));
			y -= 3;
		} else if (!v.hostHere()) { button(cx, y -= 16, cw, 16, v.hostName() + " is away: be the host", () -> Live.act(v, Msg.Act.TAKE_OVER)); y -= 3; }
		if (v.karaoke()) {
			Msg.SingerView mine = v.singers().stream().filter(s -> s.who().equals(Live.me())).findFirst().orElse(null);
			if (song == null) song = mine == null ? "" : mine.song();
			int bw = mine == null ? 74 : 44;
			y -= 17;
			typing = field(cx, y, cw - bw - (mine == null ? 2 : 48), 16, "What will you sing?", Words.LINE);
			typing.setValue(song);
			typing.moveCursorToStart(false);
			typing.setResponder(s -> song = s);
			if (mine == null) mainButton(cx + cw - bw, y, bw, 16, v.fee() == 0 ? "Sign up" : "Pay " + Money.text(v.fee()), () -> Live.act(v, Msg.Act.SIGN_UP, 0, song));
			else { button(cx + cw - 92, y, 46, 16, "Change", () -> Live.act(v, Msg.Act.SIGN_UP, 0, song)); dangerButton(cx + cw - 44, y, 44, 16, "Leave", () -> Live.act(v, Msg.Act.SIGN_OFF)); }
			y -= 3;
			Rows<Msg.SingerView> rows = rows(cx, cy + HEAD, cw, y - cy - HEAD, 24, (g, s, x, ry, w, h, hot) -> singer(g, s, x, ry, w, s.who().equals(out) ? "Really?" : hot && host ? "Take out" : ""), host ? s -> takeOut(v, s.who()) : null);
			rows.empty = "Nobody has signed up yet. Be the brave one!";
			list = rows;
		} else {
			Rows<Msg.CategoryView> rows = rows(cx, cy + HEAD, cw, y - cy - HEAD, 26, this::category, c -> { if (c.mode() == Mode.RICHEST && !host) say("The bank knows who that is.", false); else minecraft.setScreen(new HandInScreen(id, c.id())); });
			list = rows;
		}
		fill(v);
	}

	private Btn offButton(Msg.View v, int x, int y, int w) {
		return off = dangerButton(x, y, w, 15, sure ? "Really?" : "Call off", () -> { if (sure) Live.act(v, Msg.Act.CALL_OFF); else { sure = true; asked = Util.getMillis(); off.label("Really?"); } });
	}
	private void takeOut(Msg.View v, UUID singer) { if (singer.equals(out)) { out = null; Live.act(v, Msg.Act.OUT, singer); } else { out = singer; asked = Util.getMillis(); } }
	@Override public void tick() {
		super.tick();
		if (!sure && out == null || Util.getMillis() - asked < 4000) return;
		sure = false;
		out = null;
		if (off != null) off.label("Call off");
	}

	private void running(Msg.View v) {
		int y = cy + ch;
		if (Live.host(v)) {
			mainButton(cx, y -= 20, cw, 20, v.next(), () -> { sure = false; Live.next(v); });
			y -= 17;
			boolean sing = v.beat() == Beat.SING;
			int n = sing ? 3 : 2, w = (cw - (n - 1) * 2) / n, x = cx;
			offButton(v, x, y, w);
			x += w + 2;
			if (sing) {
				UUID now = v.singers().get(v.round()).who();
				Btn later = button(x, y, w, 15, "Sing later", () -> Live.act(v, Msg.Act.LATER, now));
				later.active = v.round() < v.singers().size() - 1;
				button(x + w + 2, y, cx + cw - x - w - 2, 15, "Take out", () -> Live.act(v, Msg.Act.OUT, now));
			} else button(x, y, cx + cw - x, 15, "One back", () -> Live.act(v, Msg.Act.BACK)).active = v.back();
			y -= 3;
		} else if (!v.hostHere()) { button(cx, y -= 18, cw, 18, v.hostName() + " is away: be the host", () -> Live.act(v, Msg.Act.TAKE_OVER)); y -= 3; }
		if (v.mayVote() > 0) { Btn b = button(cx, y -= 18, cw, 18, v.mayVote() == 1 ? "Vote now" : "Change your vote", () -> minecraft.setScreen(new VoteScreen(id, this))); b.kind = v.mayVote() == 1 && !Live.host(v) ? Btn.Kind.MAIN : Btn.Kind.QUIET; y -= 3; }
		listTop = cy;
		listBottom = y;
	}

	// ---- drawing ----

	private void category(GuiGraphics g, Msg.CategoryView c, int x, int y, int w, int h, boolean hot) {
		boolean mine = c.mine().there(), rich = c.mode() == Mode.RICHEST;
		if (mine && !c.mine().thing().isEmpty()) g.renderItem(c.mine().thing(), x + 5, y + 5);
		else if (mine) Live.face(g, c.mine().who(), x + 6, y + 6, 14);
		else { Theme.outline(g, x + 5, y + 5, 16, 16, Theme.LINE, Theme.LINE, Theme.LINE); Theme.textCenter(g, rich ? "$" : "?", x + 13, y + 9, 12, rich ? Theme.GREEN : Theme.FAINT); }
		Theme.text(g, c.name(), x + 27, y + 4, w - 32, Theme.TEXT);
		String own = rich ? "The bank knows" : !mine ? c.mode() == Mode.THING ? "Hand in a photo" : "Name somebody" : c.mode() == Mode.THING ? c.mine().text().isEmpty() ? "by " + c.mine().name() : "\"" + c.mine().text() + "\"" : c.mine().name();
		int n = rich ? 0 : Theme.textRight(g, c.entries() + " in", x + w - 6, y + 15, 40, c.entries() > 0 ? Theme.GREEN : Theme.FAINT);
		Theme.text(g, own, x + 27, y + 15, w - 38 - n, mine ? Theme.BRASS_LIGHT : rich ? Theme.DIM : Theme.AMBER);
	}

	private static void singer(GuiGraphics g, Msg.SingerView s, int x, int y, int w, String out) {
		Live.face(g, s.who(), x + 5, y + 5, 14);
		int r = !out.isEmpty() ? Theme.textRight(g, out, x + w - 6, y + 8, 60, Theme.RED) : s.here() ? 0 : Theme.textRight(g, "away", x + w - 6, y + 8, 40, Theme.FAINT);
		Theme.text(g, s.name(), x + 25, y + 3, w - 34 - r, Theme.TEXT);
		Theme.text(g, s.song().isEmpty() ? "It is a surprise" : "\"" + s.song() + "\"", x + 25, y + 13, w - 34 - r, Theme.DIM);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Msg.View v = Live.get(id);
		if (v == null) return;
		if (!v.on()) {
			Live.face(g, v.host(), cx + 1, cy + 3, 16);
			Theme.text(g, v.hostName() + ", at " + v.stageName(), cx + 23, cy + 2, cw - 24, Theme.TEXT);
			String line = v.karaoke() ? v.pot() > 0 ? "The best one wins " + Money.text(v.pot()) : "For glory and a golden microphone" : "Hand in, then come and watch";
			Theme.text(g, line, cx + 23, cy + 13, cw - 24, v.karaoke() && v.pot() > 0 ? Theme.GREEN : Theme.DIM);
			Theme.text(g, Live.way(v.stage()), cx + 1, cy + 25, cw - 2, Theme.DIM);
			return;
		}
		// The screen in the hall, as large as there is room, with a line below it.
		int room = listBottom - listTop - 24, w = cw, h = Math.min(room, w * 2 / 3);
		if (h < 24) return;
		int px = cx, py = listTop;
		MenuCanvas.draw(g, v.slide(), px, py, w, h);
		int y = py + h + 4;
		if (v.beat() == Beat.VOTE) {
			Theme.bar(g, cx, y, cw, 3, Live.left(v) / (v.karaoke() ? 500.0 : 800.0), Live.left(v) < 200 ? Theme.AMBER : Theme.BRASS);
			Theme.textRight(g, Live.left(v) / 20 + 1 + " s", cx + cw - 1, y + 7, 40, Theme.DIM);
			Theme.text(g, v.voted() + " of " + v.voters() + " have voted", cx + 1, y + 7, cw - 46, Theme.TEXT);
			return;
		}
		Theme.text(g, below(v), cx + 1, y + 1, cw - 2, Theme.TEXT);
		// Only who is in the hall can vote, so the others are told where it is.
		Theme.text(g, !Live.hall(v.stage()) ? Live.way(v.stage()) : Live.host(v) ? "You lead through the show" : v.hostName() + " leads through the show", cx + 1, y + 12, cw - 2, Theme.DIM);
	}

	private static String below(Msg.View v) {
		if (!v.karaoke()) return switch (v.beat()) { case OPENING, END -> v.title(); default -> v.round() < v.categories().size() ? "Category " + (v.round() + 1) + " of " + v.categories().size() + ": " + v.categories().get(v.round()).name() : v.title(); };
		Msg.SingerView now = v.round() < v.singers().size() ? v.singers().get(v.round()) : null;
		if (now == null || v.beat() == Beat.OPENING || v.beat() == Beat.END) return v.title();
		if (v.beat() == Beat.SING) return now.name() + (now.here() ? " is singing" : " is not here: later, or take out");
		if (v.round() + 1 < v.singers().size()) return "Next: " + v.singers().get(v.round() + 1).name();
		return now.tenths() < 0 ? "All have sung" : now.name() + " got " + Tally.Score.text(now.tenths());
	}
}
