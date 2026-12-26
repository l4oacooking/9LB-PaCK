package dev.season.client.races;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.races.Fees;
import dev.season.races.RacesNet;
import dev.season.races.RacesNet.Change;
import dev.season.races.RacesNet.Stop;
import dev.season.races.Route;
import dev.season.races.Track;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** The track book: what the track is called, what it costs, and every plate of it. */
final class BookScreen extends PanelScreen {
	private RacesNet.Settings s;
	private int tab;
	/** Which plate is chosen, as {@link Stop#index} counts. */
	private int chosen = -1;
	/** Being typed; null means nobody has touched it since it was saved. */
	private String name, fee;
	private Field nameField, feeField;
	private Btn saveName, saveFee;
	/** What the server has been asked for last. */
	private Change asked;
	private Rows<Stop> list;
	/** Something that cannot be undone wants a second click. */
	private Change sure;

	BookScreen(RacesNet.Settings s) { super("Track book", 340, 224); this.s = s; }

	void set(RacesNet.Settings now) {
		if (!now.track().equals(s.track())) return;
		// What has been saved is not being typed any more. What was refused stays, so it can be put right, and so does what waits for its own button.
		if (!now.bad() && asked == Change.NAME) name = null;
		if (!now.bad() && asked == Change.FEE) fee = null;
		s = now;
		chosen = Mth.clamp(chosen, -1, s.stops().size() - 2);
		sure = null;
		refresh();
		if (!now.say().isEmpty()) say(now.say(), now.bad());
	}

	private void send(Change what, int index, long number, String text) { asked = what; ClientNet.send(new RacesNet.Edit(s.track(), what, index, number, text)); }
	private void send(Change what, long number) { send(what, 0, number, ""); }

	private void tab(int n) { tab = n; sure = null; refresh(); }

	@Override protected void build() {
		int top = cy + tabs(tab, this::tab, "Track", "Way", "More");
		if (tab == 0) track(top); else if (tab == 1) way(top); else more(top);
	}

	// ---- the track ----

	private int label() { return Math.min(92, cw / 3); }

	private void track(int y) {
		int x = cx + label(), w = cw - label();
		nameField = field(x, y, w - 48, 16, "Name", Track.LONGEST_NAME);
		nameField.setValue(name == null ? s.name() : name);
		nameField.setResponder(t -> { name = t; unsaved(); });
		saveName = button(x + w - 44, y, 44, 16, "Save", () -> send(Change.NAME, 0, 0, nameField.getValue()));
		int half = (w - 4) / 2;
		button(x, y + 20, half, 16, "On foot", () -> send(Change.BOATS, 0)).on = !s.boats();
		button(x + half + 4, y + 20, half, 16, "Boats", () -> send(Change.BOATS, 1)).on = s.boats();
		steps(x, y + 40, 24, s.laps(), 1, Route.MOST_LAPS, n -> send(Change.LAPS, n));
		steps(x, y + 60, 24, s.depth(), 2, Track.DEEPEST, n -> send(Change.DEPTH, n));
		feeField = numberField(x, y + 80, w - 48, 16, "Free");
		feeField.setValue(fee == null ? s.fee() == 0 ? "" : "" + s.fee() : fee);
		feeField.setResponder(t -> { fee = t; unsaved(); });
		saveFee = button(x + w - 44, y + 80, 44, 16, "Save", () -> send(Change.FEE, feeField.getValue().isEmpty() ? 0 : feeField.number().orElse(Fees.MOST)));
		unsaved();
		int by = cy + ch - 18, side = (cw - 6) / 2;
		// With the book in the hand a right-click on the start opens this book, so the way to the race goes through here.
		button(cx, by, side, 18, "Try it out", () -> ClientNet.send(new RacesNet.Act(RacesNet.Do.LOOK, s.track(), 0))).active = s.stops().size() > 1;
		if (s.free()) button(cx + side + 6, by, side, 18, "Close the track", () -> send(Change.OPEN, 0));
		else mainButton(cx + side + 6, by, side, 18, "Open for everybody", () -> { if (saveFee.kind == Btn.Kind.MAIN) say("Save the entry you have typed first.", true); else send(Change.OPEN, 1); }).active = s.problem().isEmpty();
	}

	/** Enter saves what is being typed. */
	@Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
		if (tab == 0 && e.isConfirmation() && (nameField.isFocused() || feeField.isFocused())) { (nameField.isFocused() ? saveName : saveFee).onPress(e); return true; }
		return super.keyPressed(e);
	}

	/** The button turns to brass while something typed waits for it. */
	private void unsaved() {
		saveName.kind = name != null && !name.strip().equals(s.name()) ? Btn.Kind.MAIN : Btn.Kind.QUIET;
		saveFee.kind = fee != null && !fee.equals(s.fee() == 0 ? "" : "" + s.fee()) ? Btn.Kind.MAIN : Btn.Kind.QUIET;
	}

	/** Less, a number, more. The number itself is drawn in {@link #draw}. */
	private void steps(int x, int y, int room, int now, int least, int most, java.util.function.IntConsumer to) {
		button(x, y, 16, 16, "-", () -> to.accept(now - 1)).active = now > least;
		button(x + 16 + room, y, 16, 16, "+", () -> to.accept(now + 1)).active = now < most;
	}

	private void drawTrack(GuiGraphics g, int y) {
		int x = cx + label(), w = cw - label();
		String[] names = { "Name", "Kind", "Laps", "Fallen after", "Entry" };
		for (int i = 0; i < names.length; i++) Theme.text(g, names[i], cx, y + 4 + i * 20, label() - 6, Theme.DIM);
		Theme.textCenter(g, "" + s.laps(), x + 28, y + 44, 24, Theme.TEXT);
		Theme.textCenter(g, "" + s.depth(), x + 28, y + 64, 24, Theme.TEXT);
		Theme.text(g, s.laps() > 1 ? "times around" : "once to the finish", x + 62, y + 44, w - 62, Theme.FAINT);
		Theme.text(g, "blocks below the plates", x + 62, y + 64, w - 62, Theme.FAINT);
		int room = cy + ch - 22 - (y + 100);
		String t = !s.problem().isEmpty() ? s.problem() : s.fee() > 0 ? "You get " + Fees.BUILDER + "% of every entry, the winner the rest. Alone against the clock the rest waits as a jackpot for the next best time." : "With an entry you get " + Fees.BUILDER + "% of it, and the winner gets the rest.";
		if (room >= 10) Theme.paragraph(g, room < 20 ? Theme.font().plainSubstrByWidth(t, cw) : t, cx, y + 101, cw, s.problem().isEmpty() ? Theme.FAINT : Theme.AMBER);
	}

	// ---- the way ----

	private int mapWidth() { return Math.min(120, cw * 2 / 5); }

	private void way(int y) {
		int left = cx + mapWidth() + 8, w = cx + cw - left, by = cy + ch - 16;
		double scroll = list == null ? 0 : list.scroll();
		list = rows(left, y, w, by - 20 - y - 4, 15, (g, p, x, ly, rw, h, hot) -> {
			boolean on = p.index() == chosen;
			if (on) Theme.outline(g, x, ly, rw, h, Theme.BRASS, Theme.BRASS, Theme.BRASS_DARK);
			Theme.text(g, title(p.index()), x + 6, ly + 4, rw - 60, on ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.textRight(g, p.reach() == 0 ? "1 wide" : p.reach() * 2 + 1 + " wide", x + rw - 6, ly + 4, 50, Theme.FAINT);
		}, p -> { chosen = p.index(); refresh(); });
		list.set(s.stops());
		list.scroll(scroll);
		boolean checkpoint = chosen >= 0 && chosen < checkpoints(), taken = chosen >= 0 && chosen < s.stops().size() - 1;
		int reach = s.stops().get(chosen + 1).reach(), q = (w - 9) / 4;
		button(left, by - 19, q, 16, "Wider", () -> send(Change.REACH, chosen, reach + 1, "")).active = s.loose() && reach < Route.MOST_REACH;
		button(left + q + 3, by - 19, w - q * 2 - 6, 16, "Narrower", () -> send(Change.REACH, chosen, reach - 1, "")).active = s.loose() && reach > 0;
		button(left + w - q, by - 19, q, 16, "Out", () -> send(Change.TAKE_OUT, chosen, 0, "")).active = s.loose() && taken;
		int half = (w - 3) / 2;
		button(left, by, half, 16, "Earlier", () -> { int at = chosen--; send(Change.UP, at, 0, ""); }).active = s.loose() && checkpoint && chosen > 0;
		button(left + half + 3, by, half, 16, "Later", () -> { int at = chosen++; send(Change.DOWN, at, 0, ""); }).active = s.loose() && checkpoint && chosen < checkpoints() - 1;
	}

	private int checkpoints() { return s.stops().size() - (s.ends() ? 2 : 1); }
	private String title(int index) { return index < 0 ? s.ends() ? "Start" : "Start and finish" : index == checkpoints() ? "Finish" : "Checkpoint " + (index + 1); }

	private void drawWay(GuiGraphics g, int y) {
		java.util.List<BlockPos> way = new java.util.ArrayList<>(s.stops().stream().map(Stop::pos).toList());
		boolean round = !s.ends() && way.size() > 1;
		if (round) way.add(way.getFirst());
		int mw = mapWidth(), h = cy + ch - y - 12;
		TrackMap.draw(g, way, round, s.boats(), cx, y, mw, h, chosen);
		Theme.text(g, s.length() + " m" + (s.loose() ? "" : ", fixed"), cx, cy + ch - 9, mw, Theme.DIM);
	}

	// ---- the rest ----

	private void more(int y) {
		int by = cy + ch - 18, half = (cw - 6) / 2;
		button(cx, by, half, 18, sure == Change.START_OVER ? "Really start over" : "Start over", () -> ask(Change.START_OVER)).active = !s.loose();
		dangerButton(cx + half + 6, by, half, 18, sure == Change.GIVE_UP ? "Really give it up" : "Give the track up", () -> ask(Change.GIVE_UP));
	}
	private void ask(Change what) { if (sure == what) { sure = null; send(what, 0); } else { sure = what; refresh(); } }

	private void drawMore(GuiGraphics g, int y) {
		int third = (cw - 8) / 3;
		String[][] facts = { { "Races", "" + s.runs() }, { "You earned", Money.text(s.earned()) }, { "Jackpot", Money.text(s.pot()) } };
		for (int i = 0; i < 3; i++) {
			int x = cx + i * (third + 4);
			Theme.card(g, x, y, third, 28, false);
			Theme.text(g, facts[i][0], x + 6, y + 5, third - 12, Theme.DIM);
			Theme.text(g, facts[i][1], x + 6, y + 16, third - 12, i == 0 ? Theme.TEXT : Theme.GREEN);
		}
		String t = sure == Change.START_OVER ? "All best times are forgotten, and everybody gets back what they have in the jackpot. Then you can change the way."
			: sure == Change.GIVE_UP ? "The track with its best times is gone, the jackpot is paid back. The plates stay where they are, and you can take them away."
			: s.loose() ? "New checkpoints: put a plate down and right-click it with this book. While you hold the book in the other hand, plates join the track by themselves, and you see the way as golden dots."
			: "As long as there are best times the way stays as it is, so that all times are for the same race. To change it, start over.";
		Theme.paragraph(g, t, cx, y + 36, cw, sure != null ? Theme.AMBER : Theme.DIM);
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Theme.textRight(g, s.name() + (s.free() ? "  open" : "  closed"), cx + cw, py + 12, cw - 90, s.free() ? Theme.GREEN : Theme.DIM);
		int y = cy + 19;
		if (tab == 0) drawTrack(g, y); else if (tab == 1) drawWay(g, y); else drawMore(g, y);
	}
}
