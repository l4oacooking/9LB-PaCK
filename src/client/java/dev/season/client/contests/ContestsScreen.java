package dev.season.client.contests;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import dev.season.contests.Words;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/** The app: what is on, a new contest, and the hall of fame. */
final class ContestsScreen extends AppScreen implements Live.Watcher {
	static final int NOW = 0, NEW = 1, FAME = 2;
	static final ItemStack CUP = new ItemStack(Contests.CUP), MICROPHONE = new ItemStack(Contests.MICROPHONE);
	/** A category somebody can choose, their own ones included. */
	record Idea(String name, Mode mode, String hint) {}
	static final List<Idea> IDEAS = List.of(new Idea("Best photo", Mode.THING, "One photo each"), new Idea("Best building", Mode.THING, "With a photo of it"), new Idea("Funniest death", Mode.PERSON, "Who, and how?"),
		new Idea("Richest player", Mode.RICHEST, "The bank knows"), new Idea("Most helpful", Mode.PERSON, "Who, and why?"), new Idea("Biggest thief", Mode.PERSON, "Who, and why?"), new Idea("Best dressed", Mode.PERSON, "Who, and why?"), new Idea("Cutest animal", Mode.THING, "A photo of it"));

	/** What has been chosen so far; it stays when the app is closed. */
	private static Kind kind = Kind.AWARDS;
	private static String title = "", fee = "";
	private static GlobalPos stage;
	private static List<Idea> ideas = IDEAS;
	private static List<Idea> chosen = IDEAS.subList(0, 4);
	private static boolean ownPerson;

	private int tab;
	private String own = "";
	private double scroll;
	private Rows<?> list;
	private Field typing;

	ContestsScreen() { this(NOW); }
	ContestsScreen(int tab) { super(Contests.APP, "Contests"); this.tab = tab; }
	/** A new contest on this stage. */
	static ContestsScreen fresh(Kind k, GlobalPos at) { kind = k; stage = at; return new ContestsScreen(NEW); }

	@Override public void changed() {
		// Building again would throw the cursor out of what is being typed.
		if (tab == NEW && typing != null && getFocused() instanceof Field && !Live.state.stages().isEmpty()) return;
		if (list != null) scroll = list.scroll();
		refresh();
	}

	@Override protected void build() {
		int t = tabs(tab, n -> { tab = n; scroll = 0; list = null; refresh(); }, "On now", "New", "Winners"), y = cy + t, h = ch - t;
		typing = null;
		list = null;
		switch (tab) {
			case NOW -> {
				Rows<Msg.View> rows = rows(cx, y, cw, h - (Live.state.contests().isEmpty() ? 22 : 0), 37, this::contest, v -> minecraft.setScreen(new ContestPage(v.id())));
				rows.empty = Live.state.stages().isEmpty() ? "Awards days and karaoke contests take place on your own stage. Craft a stage plate, put it on the stage, and start one under \"New\"." : "Nothing is on. Start an awards day or a karaoke contest!";
				rows.set(Live.state.contests());
				rows.scroll(scroll);
				list = rows;
				if (Live.state.contests().isEmpty()) mainButton(cx, cy + ch - 18, cw, 18, "New contest", () -> { tab = NEW; refresh(); });
			}
			case NEW -> form(y, h);
			default -> {
				Rows<Msg.PastView> rows = rows(cx, y, cw, h, 36, ContestsScreen::past, null);
				rows.empty = "Nobody has won a trophy yet. The first name in this hall of fame could be yours.";
				rows.set(Live.state.past());
				rows.scroll(scroll);
				list = rows;
			}
		}
	}

	private Msg.StageView stage() { return Live.state.stages().stream().filter(s -> s.at().equals(stage)).findFirst().orElse(Live.state.stages().isEmpty() ? null : Live.state.stages().getFirst()); }
	private void step(int by) {
		List<Msg.StageView> all = Live.state.stages();
		if (!all.isEmpty()) stage = all.get(Math.floorMod(all.indexOf(stage()) + by, all.size())).at();
	}

	private void form(int y, int h) {
		int half = (cw - 2) / 2, bottom = y + h;
		button(cx, y, half, 16, "Awards day", () -> { kind = Kind.AWARDS; refresh(); }).on = kind == Kind.AWARDS;
		button(cx + half + 2, y, cw - half - 2, 16, "Karaoke contest", () -> { kind = Kind.KARAOKE; refresh(); }).on = kind == Kind.KARAOKE;
		typing = field(cx, y + 19, cw, 16, "Name, like \"" + (kind == Kind.AWARDS ? "The Golden Creepers" : "Voice of the Village") + "\"", Words.TITLE);
		typing.setValue(title);
		typing.setResponder(s -> title = s);
		boolean several = Live.state.stages().size() > 1;
		if (several) { button(cx, y + 38, 14, 16, "<", () -> step(-1)); button(cx + cw - 14, y + 38, 14, 16, ">", () -> step(1)); }
		Btn start = mainButton(cx, bottom - 18, cw, 18, "Tell everybody", this::open);
		start.active = stage() != null && (kind == Kind.KARAOKE || !chosen.isEmpty());
		if (kind == Kind.KARAOKE) {
			Field f = numberField(cx + cw - 76, y + 57, 76, 16, "free");
			f.setValue(fee);
			f.setResponder(s -> fee = s);
			return;
		}
		int top = y + 57, foot = bottom - 39;
		if (foot - top >= 30) {
			Rows<Idea> rows = rows(cx, top, cw, foot - top, 14, this::idea, i -> {
				List<Idea> now = new ArrayList<>(chosen);
				if (!now.remove(i)) now.add(i);
				// In the order of the list, so that nobody has to think about it.
				chosen = ideas.stream().filter(now::contains).toList();
				if (list != null) scroll = list.scroll();
				refresh();
			});
			rows.set(ideas);
			rows.scroll(scroll);
			list = rows;
		}
		Field mine = field(cx, bottom - 36, cw - 82, 15, "Your own category", Words.CATEGORY);
		mine.setValue(own);
		mine.setResponder(s -> own = s);
		button(cx + cw - 80, bottom - 36, 48, 15, ownPerson ? "Person" : "Photo", () -> { ownPerson = !ownPerson; refresh(); });
		button(cx + cw - 30, bottom - 36, 30, 15, "Add", this::add);
	}

	private void add() {
		String name = Words.clean(own, Words.CATEGORY);
		if (name.isEmpty()) { say("Give your category a name first.", true); return; }
		if (ideas.stream().anyMatch(i -> i.name().equalsIgnoreCase(name))) { say("There is one with this name.", true); return; }
		Idea i = new Idea(name, ownPerson ? Mode.PERSON : Mode.THING, "Your own idea");
		ideas = plus(ideas, i);
		chosen = plus(chosen, i);
		own = "";
		scroll = 1e6;
		refresh();
	}
	private static List<Idea> plus(List<Idea> all, Idea one) { List<Idea> l = new ArrayList<>(all); l.add(one); return List.copyOf(l); }

	private void open() {
		Msg.StageView at = stage();
		if (at == null) return;
		long pay;
		try { pay = kind == Kind.AWARDS || fee.isEmpty() ? 0 : Long.parseLong(fee); } catch (NumberFormatException e) { say("That is too much.", true); return; }
		ClientNet.send(new Msg.Open(kind, title, at.at(), pay, chosen.stream().map(i -> new Msg.Wish(i.name(), i.mode())).toList()));
	}
	/** It has worked, so the next one starts empty. */
	static void opened() { title = ""; fee = ""; }

	@Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
		if (tab == NEW && e.isConfirmation() && getFocused() instanceof Field f && f != typing && !own.isEmpty()) { add(); return true; }
		return super.keyPressed(e);
	}

	// ---- drawing ----

	private void contest(GuiGraphics g, Msg.View v, int x, int y, int w, int h, boolean hot) {
		g.renderItem(v.karaoke() ? MICROPHONE : CUP, x + 6, y + 10);
		int tx = x + 28, tw = w - 34;
		Theme.text(g, v.title(), tx, y + 4, tw, v.on() ? Theme.BRASS_LIGHT : Theme.TEXT);
		Theme.text(g, (Live.hall(v.stage()) ? "In this hall" : Live.far(v.stage())) + ", by " + v.hostName(), tx, y + 15, tw, Theme.DIM);
		String now;
		int color = Theme.AMBER;
		if (v.on()) { now = v.mayVote() == 1 ? "Vote now!" : "The show is running"; color = Theme.GREEN; }
		else if (v.karaoke()) {
			boolean in = v.singers().stream().anyMatch(s -> s.who().equals(Live.me()));
			now = Words.many(v.singers().size(), "singer") + (in ? ", you too" : v.fee() == 0 ? ", sign up for free" : ", sign up for " + Money.text(v.fee()));
			if (in) color = Theme.GREEN;
		} else {
			long open = v.categories().stream().filter(c -> c.mode() != Mode.RICHEST && !c.mine().there()).count();
			now = open == 0 ? "Everything handed in" : "Hand in for " + open + (open == 1 ? " category" : " categories");
			if (open == 0) color = Theme.GREEN;
		}
		Theme.text(g, now, tx, y + 26, tw, color);
	}

	private void idea(GuiGraphics g, Idea i, int x, int y, int w, int h, boolean hot) {
		boolean on = chosen.contains(i);
		tick(g, x + 4, y + 3, on);
		int nw = Theme.text(g, i.name(), x + 17, y + 3, w - 24, on ? Theme.TEXT : Theme.DIM);
		Theme.textRight(g, i.hint(), x + w - 5, y + 3, w - nw - 28, Theme.FAINT);
	}
	/** A small box, with a tick in it or not. */
	private static void tick(GuiGraphics g, int x, int y, boolean on) {
		Theme.chip(g, x, y, 9, 9, on ? Theme.BRASS : Theme.LINE);
		Theme.chip(g, x + 1, y + 1, 7, 7, on ? Theme.BRASS_LIGHT : 0xff0d0906);
		if (on) for (int[] p : new int[][] {{2, 4}, {3, 5}, {4, 4}, {5, 3}, {6, 2}}) g.fill(x + p[0], y + p[1], x + p[0] + 1, y + p[1] + 2, 0xff2a1a0c);
	}

	private static void past(GuiGraphics g, Msg.PastView p, int x, int y, int w, int h, boolean hot) {
		g.renderItem(p.thing().isEmpty() ? p.kind() == Kind.KARAOKE ? MICROPHONE : CUP : p.thing(), x + 6, y + 10);
		long days = p.ago() / Clock.DAY;
		String ago = days == 0 ? "today" : Words.many((int) days, "day") + " ago";
		Theme.text(g, p.category(), x + 28, y + 4, w - 34, Theme.BRASS_LIGHT);
		Theme.text(g, Words.join(p.who()) + (p.text().isEmpty() ? "" : ", \"" + p.text() + "\""), x + 28, y + 15, w - 34, Theme.TEXT);
		int aw = Theme.textRight(g, ago, x + w - 6, y + 26, 80, Theme.FAINT);
		Theme.text(g, p.contest(), x + 28, y + 26, w - 42 - aw, Theme.DIM);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (tab != NEW) return;
		int y = cy + 19;
		Msg.StageView at = stage();
		int pad = Live.state.stages().size() > 1 ? 16 : 0;
		Theme.card(g, cx + pad, y + 38, cw - 2 * pad, 16, false);
		Theme.textCenter(g, at == null ? "Put a stage plate on a stage first" : "Stage: " + at.name(), cx + cw / 2, y + 42, cw - 2 * pad - 8, at == null ? Theme.AMBER : Theme.TEXT);
		if (kind != Kind.KARAOKE) return;
		Theme.text(g, "Every singer pays", cx + 2, y + 61, cw - 84, Theme.TEXT);
		int room = cy + ch - 24 - (y + 78);
		g.enableScissor(cx, y + 78, cx + cw, y + 78 + Math.max(0, room));
		Theme.paragraph(g, "Singers sign up and the order is drawn. After each song everybody in the hall gives 1 to 10 points. The best one gets what all have paid, and a golden microphone.", cx + 2, y + 78, cw - 4, Theme.DIM);
		g.disableScissor();
	}
}
