package dev.season.client.arena;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.arena.Game;
import dev.season.arena.Surprise;
import dev.season.arena.Talk;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** The app: start a tournament or join the one that is about to begin, see who won what, and who is the best. */
final class TournamentsScreen extends AppScreen {
	private static final int PLAY = 0, WINNERS = 1, BEST = 2;
	/** Stay as they were when the app is opened again. */
	private static String chosen = "";
	private static boolean own;
	/** One bit for each of the choices a game has of its own; only bingo has some. */
	private static int ways;
	private int tab = PLAY;
	private String fee = "";
	private Field feeField;
	private Rows<?> list;
	private double scroll;
	/** Start was pressed, and the server has not answered yet. */
	private boolean waiting;
	/** The list of games is shown although a big one is announced. */
	private boolean others;

	TournamentsScreen() { super("tournaments", "Tournaments"); }
	@Override protected boolean wide() { return true; }

	/** News from the server may come while somebody types the fee. */
	void changed() {
		boolean typing = feeField != null && feeField.isFocused();
		int at = typing ? feeField.getCursorPosition() : 0;
		refresh();
		if (typing && feeField != null) { setFocused(feeField); feeField.moveCursorTo(at, false); }
	}
	void answer(String why) {
		waiting = false;
		if (why.isEmpty()) others = false;
		refresh();
		if (!why.isEmpty()) say(why, true);
	}

	private Talk.Kind kind() {
		List<Talk.Kind> all = Live.state.games();
		return all.stream().filter(k -> k.id().equals(chosen)).findFirst().orElse(all.isEmpty() ? null : all.getFirst());
	}

	@Override protected void build() {
		if (list != null) scroll = list.scroll();
		feeField = null;
		if (!Live.call.byItself()) others = false;
		int top = tabs(tab, n -> { tab = n; scroll = 0; list = null; refresh(); }, "Play", "Winners", "Best"), y = cy + top, h = ch - top;
		switch (tab) {
			case PLAY -> { if (one()) running(y, h); else games(y, h); }
			case WINNERS -> {
				Rows<Talk.Past> rows = rows(cx, y, cw, h, 26, TournamentsScreen::past, null);
				rows.empty = "Nobody has won anything yet. Start a tournament and be the first.";
				rows.set(Live.state.past());
				keep(rows);
			}
			case BEST -> {
				Rows<Talk.Best> rows = rows(cx, y, cw, h, 24, this::best, null);
				rows.empty = "Whoever plays a tournament shows up here, with everything they have won.";
				rows.set(Live.state.best());
				keep(rows);
			}
		}
	}
	/** The tab shows the tournament there is, and not the list of games. */
	private boolean one() { return Live.call.stage() != Talk.Stage.NONE && !others; }
	private void keep(Rows<?> rows) { list = rows; rows.scroll(scroll); }

	// ---- while there is one

	private void running(int y, int h) {
		Talk.Call c = Live.call;
		int by = y + h - 18;
		boolean mine = c.mine() == 1;
		list = null;
		switch (c.stage()) {
			case ASK -> {
				int x = cx, w = cw;
				// Minutes before a big game that starts by itself there is time for a small one.
				if (c.byItself() && Surprise.givesWay(Live.callLeft(), c.in().size(), c.min())) {
					int other = (cw - 8) / 3;
					button(cx, by, other, 18, "Other games", () -> { others = true; scroll = 0; refresh(); });
					x += other + 4;
					w -= other + 4;
				}
				int no = (w - 4) / 2;
				if (mine) button(x, by, w, 18, c.here() ? "Not this time" : "Do not play", () -> press(Talk.Click.LEAVE));
				else if (c.here()) mainButton(x, by, w, 18, "Play after all", () -> press(Talk.Click.JOIN));
				else {
					button(x, by, no, 18, "Not now", () -> press(Talk.Click.NOT_NOW)).active = c.mine() == 0;
					mainButton(x + no + 4, by, w - no - 4, 18, c.fee() == 0 ? "Join" : "Join for " + Money.text(c.fee()), () -> press(Talk.Click.JOIN));
				}
			}
			case LAND -> { if (mine) button(cx, by, cw, 18, c.here() ? "Not this time" : "Do not play", () -> press(Talk.Click.LEAVE)); }
			case PLAY -> {
				if (Live.in()) dangerButton(cx, by, cw, 18, Live.inside.role() == Talk.Role.WATCHES ? "Go home" : "Give up and go home", () -> { press(Talk.Click.LEAVE); onClose(); });
				else mainButton(cx, by, cw, 18, "Watch", () -> { press(Talk.Click.WATCH); onClose(); });
			}
			default -> {}
		}
	}
	private static void press(Talk.Click what) { ClientNet.send(new Talk.Press(what)); }

	private void drawRunning(GuiGraphics g, int y, int h) {
		Talk.Call c = Live.call;
		String now = switch (c.stage()) {
			case ASK -> c.drawn() ? "You are the one they hunt. Run! " + Live.clock(Live.callLeft()) : c.here() ? "Starts right here in " + Live.clock(Live.callLeft()) + ", and everybody is in it" : c.byItself() ? "Starts by itself in " + Live.clock(Live.callLeft()) + " and costs nothing" : "Starts in " + Live.clock(Live.callLeft()) + ", or as soon as everybody has answered";
			case LAND -> c.here() ? "It starts in a moment" : "The land is being made: " + c.percent() + "%";
			default -> Live.in() ? "You are in it. Your real things are kept safe until you are home." : "It is running right now";
		};
		Theme.text(g, now, cx + 1, y + 1, cw - 2, c.drawn() ? Theme.RED : Theme.AMBER);
		if (c.stage() == Talk.Stage.LAND && !c.here()) Theme.bar(g, cx, y + 11, cw, 2, c.percent() / 100.0, Theme.BRASS);
		JoinScreen.card(g, c, cx, y + 15, cw, h - 15 - 21);
	}

	// ---- while there is none

	private int left() { return Math.max(106, cw * 36 / 100); }

	private void games(int y, int h) {
		int lw = left();
		if (others) button(cx, y + h - 18, lw, 18, "Back", () -> { others = false; refresh(); });
		Rows<Talk.Kind> rows = rows(cx, y, lw, others ? h - 21 : h, 22, (g, k, x, ry, w, rh, hot) -> {
			boolean on = k == kind();
			if (on) Theme.outline(g, x, ry, w, rh, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
			g.renderItem(k.icon(), x + 3, ry + 3);
			Theme.text(g, k.title(), x + 22, ry + 7, w - 24, on ? Theme.BRASS_LIGHT : Theme.TEXT);
		}, k -> { chosen = k.id(); refresh(); });
		rows.empty = "Asking the server for the games.";
		rows.set(Live.state.games());
		keep(rows);
		Talk.Kind k = kind();
		if (k == null) return;
		int x = cx + lw + 6, w = cw - lw - 6, by = y + h - 18;
		// Everybody is in a game right where they are, so nobody can be asked for a fee.
		boolean here = k.field() == Game.Field.HERE.ordinal();
		if (!here) {
			Field f = numberField(x, by, 62, 18, "Fee: free");
			f.setValue(fee);
			f.setResponder(s -> fee = s);
			feeField = f;
		}
		int bx = here ? x : x + 66;
		int min = k.min(way(k));
		boolean few = Live.state.online() < min, poor = Live.state.money() < k.cost();
		Btn start = mainButton(bx, by, x + w - bx, 18, waiting ? "Starting" : few ? "Needs " + min + " players" : poor ? "Needs " + Money.text(k.cost()) : k.cost() > 0 ? "Start for " + Money.text(k.cost()) : "Start", this::start);
		start.active = !waiting && !Live.in() && !few && !poor;
		if (few || k.cost() > 0) start.setTooltip(Tooltip.create(Component.literal(few ? "Only " + Live.state.online() + (Live.state.online() == 1 ? " is" : " are") + " on the server right now." : (poor ? "You have " + Money.text(Live.state.money()) + ". " : "") + "What it costs goes into the pot, and the winner gets it. If it does not take place, you get it back.")));
		int row = by - 20;
		if (k.items() == Game.Items.CHOICE.ordinal()) {
			int half = (w - 2) / 2;
			choice(x, row, half, "Same items", !own, "Everybody gets the same from the game.", () -> own = false);
			choice(x + half + 2, row, w - half - 2, "Own items", own, "Everybody plays with copies of what they carry. The real things stay safe at home.", () -> own = true);
			row -= 18;
		}
		// From the bottom up, so that the first choice is on top.
		for (int i = k.choices().size() - 1; i >= 0; i--, row -= 18) {
			Game.Choice c = k.choices().get(i);
			int half = (w - 2) / 2, bit = 1 << i;
			choice(x, row, half, c.first(), (ways & bit) == 0, c.aboutFirst(), () -> ways &= ~bit);
			choice(x + half + 2, row, w - half - 2, c.second(), (ways & bit) != 0, c.aboutSecond() + (c.players() > k.min() ? " From " + c.players() + " players." : ""), () -> ways |= bit);
		}
	}
	private static int way(Talk.Kind k) { return ways & (1 << k.choices().size()) - 1; }
	private void choice(int x, int y, int w, String label, boolean on, String about, Runnable choose) {
		Btn b = button(x, y, w, 16, label, () -> { choose.run(); refresh(); });
		b.on = on;
		b.setTooltip(Tooltip.create(Component.literal(about)));
	}

	private void start() {
		Talk.Kind k = kind();
		if (k == null) return;
		long pay;
		try { pay = fee.isEmpty() || k.field() == Game.Field.HERE.ordinal() ? 0 : Long.parseLong(fee); } catch (NumberFormatException e) { say("That fee is too big.", true); return; }
		long most = Live.state.money() - k.cost();
		if (pay > most) { say(k.cost() == 0 ? "The fee cannot be more than the " + Money.text(most) + " you have." : "The fee cannot be more than the " + Money.text(most) + " you have left after starting it.", true); return; }
		waiting = true;
		ClientNet.send(new Talk.Start(k.id(), own, way(k), pay));
		refresh();
	}

	private void drawGame(GuiGraphics g, int y, int h) {
		Talk.Kind k = kind();
		if (k == null) return;
		int x = cx + left() + 6, w = cw - left() - 6, rows = (k.items() == Game.Items.CHOICE.ordinal() ? 18 : 0) + 18 * k.choices().size(), min = k.min(way(k)), bottom = y + h - 21 - rows;
		String rules = k.rules(way(k));
		int facts = k.cost() > 0 ? 33 : 23;
		y += Live.view(g, k.field(), x + 1, y + 1, w - 2, bottom - y - 11 - Live.lines(rules, w) - facts);
		Theme.text(g, k.title(), x, y, w, Theme.BRASS_LIGHT);
		y += 11;
		// From the bottom up: money, then who can play; the rules get what is left.
		String bank = k.bankIn() == 0 ? "Bank: $100 each for 3 min of play" : "The bank adds money again in " + Clock.text(k.bankIn());
		Theme.text(g, bank, x, bottom - 11, w, k.bankIn() == 0 ? Theme.GREEN : Theme.FAINT);
		boolean few = Live.state.online() < min;
		Theme.text(g, few ? "Needs " + min + " players, " + Live.state.online() + (Live.state.online() == 1 ? " is here" : " are here") : "From " + min + " players, up to " + k.minutes() + " min", x, bottom - 21, w, few ? Theme.AMBER : Theme.DIM);
		if (k.cost() > 0) Theme.text(g, "Costs " + Money.text(k.cost()) + " to start", x, bottom - 31, w, Live.state.money() < k.cost() ? Theme.RED : Theme.BRASS_LIGHT);
		g.enableScissor(x, y, x + w, Math.max(y, bottom - facts));
		Theme.paragraph(g, rules, x, y, w, Theme.TEXT);
		g.disableScissor();
	}

	// ---- winners and best

	private static void past(GuiGraphics g, Talk.Past p, int x, int y, int w, int h, boolean hot) {
		g.renderItem(p.icon(), x + 4, y + 5);
		String ago = p.ago() < Clock.MINUTE ? "just now" : Clock.text(p.ago()) + " ago";
		int right = Theme.textRight(g, p.prize() == 0 ? "Glory" : Money.text(p.prize()), x + w - 6, y + 4, 80, p.prize() == 0 ? Theme.DIM : Theme.GREEN);
		int low = Theme.textRight(g, ago, x + w - 6, y + 14, 100, Theme.FAINT);
		Theme.text(g, String.join(", ", p.winners()), x + 26, y + 4, w - 36 - right, Theme.TEXT);
		Theme.text(g, p.title() + ", " + p.players() + " players", x + 26, y + 14, w - 36 - low, Theme.DIM);
	}

	private void best(GuiGraphics g, Talk.Best b, int x, int y, int w, int h, boolean hot) {
		int place = Live.state.best().indexOf(b);
		if (place < 3 && b.won() > 0) Live.part(g, "medals", x + 4, y + 4, place * 16, 0, 16, 16, 48, 16);
		else Theme.textCenter(g, place + 1 + ".", x + 12, y + 8, 16, Theme.FAINT);
		Live.face(g, b.id(), x + 25, y + 5, 14);
		int right = Theme.textRight(g, b.won() + (b.won() == 1 ? " win" : " wins"), x + w - 6, y + 3, 60, b.won() > 0 ? Theme.BRASS_LIGHT : Theme.DIM);
		int low = Theme.textRight(g, "of " + b.played(), x + w - 6, y + 13, 60, Theme.FAINT);
		Theme.text(g, b.name(), x + 45, y + 3, w - 57 - right, Theme.TEXT);
		Theme.text(g, b.money() == 0 ? "No prize money yet" : "Won " + Money.text(b.money()), x + 45, y + 13, w - 57 - low, b.money() == 0 ? Theme.FAINT : Theme.GREEN);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (tab != PLAY) return;
		if (one()) drawRunning(g, cy + 19, ch - 19); else drawGame(g, cy + 19, ch - 19);
	}
}
