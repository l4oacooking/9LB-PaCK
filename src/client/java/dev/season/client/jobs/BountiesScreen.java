package dev.season.client.jobs;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.jobs.Bounty;
import dev.season.jobs.Jobs;
import dev.season.jobs.JobsNet;
import dev.season.jobs.PosterBlockEntity.Face;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;

/** The app "Bounties": who is wanted, and putting money on somebody. */
final class BountiesScreen extends AppScreen implements JobsClient.Hears {
	private enum Page { WANTED, POSTER, WHO, HOW_MUCH }

	private Page page = Page.WANTED;
	private UUID who;
	private String amount = "";
	private boolean secret = true;
	private long asking = -1;
	private Rows<?> list;
	private Btn act, hide, show;
	private final Once once = new Once();

	BountiesScreen() { super(Jobs.BOUNTIES, "Bounties"); }

	/** Straight to the page where money is put on somebody. */
	static BountiesScreen choose() { BountiesScreen s = new BountiesScreen(); s.page = Page.WHO; return s; }

	private void go(Page to) { page = to; asking = -1; refresh(); }

	@Override protected void back() {
		switch (page) {
			case WANTED -> super.back();
			case HOW_MUCH -> go(Page.WHO);
			default -> go(Page.WANTED);
		}
	}

	private JobsNet.Wanted wanted() { return JobsClient.heads.wanted().stream().filter(w -> w.who().equals(who)).findFirst().orElse(null); }
	private String name() { return JobsClient.heads.people().stream().filter(p -> p.who().equals(who)).map(JobsNet.Person::name).findFirst().orElse("Somebody"); }
	private long sum() { try { return Long.parseLong(amount); } catch (NumberFormatException e) { return 0; } }

	@Override public void hear(JobsNet.Say m) {
		once.answered();
		if (m.done() && page == Page.HOW_MUCH) { amount = ""; go(Page.WANTED); }
		if (asking >= 0) { asking = -1; refresh(); }
		say(m.text(), m.bad());
	}

	@Override protected void build() {
		list = null;
		act = hide = show = null;
		int bottom = cy + ch;
		switch (page) {
			case WANTED -> {
				Rows<JobsNet.Wanted> r = rows(cx, cy, cw, ch - 23, 36, this::wantedRow, w -> { who = w.who(); go(Page.POSTER); });
				r.empty = "Nobody is wanted. Is somebody getting on your nerves? Put money on their head and see who goes hunting.";
				list = r;
				mainButton(cx, bottom - 19, cw, 19, "Put money on a head", () -> go(Page.WHO));
			}
			case POSTER -> {
				int top = cy + posterHeight() + 6;
				boolean ask = asking >= 0;
				Rows<JobsNet.Line> r = rows(cx, top, cw, bottom - top - 23, 16, this::line, l -> { if (l.price() > 0) { asking = l.id(); refresh(); } });
				list = r;
				boolean me = who.equals(JobsClient.me());
				if (ask) {
					act = mainButton(cx, bottom - 19, cw - 52, 19, "", () -> { JobsNet.Line l = asked(); if (l != null) once.send(new JobsNet.FindOut(l.id(), l.price())); });
					button(cx + cw - 50, bottom - 19, 50, 19, "No", () -> { asking = -1; refresh(); });
				} else if (!me) mainButton(cx, bottom - 19, cw, 19, "Put more on this head", () -> go(Page.HOW_MUCH));
			}
			case WHO -> {
				Rows<JobsNet.Person> r = rows(cx, cy + 14, cw, ch - 14, 24, this::person, p -> { who = p.who(); go(Page.HOW_MUCH); });
				r.empty = "Nobody else has ever been here. Invite some friends first.";
				list = r;
			}
			case HOW_MUCH -> {
				int y = cy + 46, half = (cw - 2) / 2;
				Field f = numberField(cx + 44, y, cw - 44, 17, "at least " + Money.text(Bounty.LEAST));
				f.setValue(amount);
				f.setResponder(s -> amount = s);
				long[] some = { 200, 500, 1000, 5000 };
				for (int i = 0; i < 4; i++) { long n = some[i]; button(cx + i * (cw + 2) / 4, y + 20, (cw - 6) / 4 + i % 2, 15, Money.text(n), () -> f.setValue("" + n)); }
				hide = button(cx, y + 41, half, 17, "In secret", () -> secret = true);
				show = button(cx + half + 2, y + 41, half, 17, "In my name", () -> secret = false);
				act = mainButton(cx, bottom - 20, cw, 20, "", () -> once.send(new JobsNet.PutBounty(who, sum(), secret)));
				setInitialFocus(f);
			}
		}
		if (list != null) feed();
	}

	private JobsNet.Line asked() { JobsNet.Wanted w = wanted(); return w == null ? null : w.lines().stream().filter(l -> l.id() == asking).findFirst().orElse(null); }

	@SuppressWarnings("unchecked") private void feed() {
		switch (page) {
			case WANTED -> {
				List<JobsNet.Wanted> all = new ArrayList<>(JobsClient.heads.wanted());
				JobsNet.Wanted me = JobsClient.mine();
				if (me != null) { all.remove(me); all.addFirst(me); }
				((Rows<JobsNet.Wanted>) list).set(all);
			}
			case POSTER -> { JobsNet.Wanted w = wanted(); ((Rows<JobsNet.Line>) list).set(w == null ? List.of() : w.lines()); }
			case WHO -> ((Rows<JobsNet.Person>) list).set(JobsClient.heads.people());
			default -> {}
		}
	}

	private int posterHeight() { return Math.min(144, ch - 62); }

	// ---- drawing ----

	private static void framed(GuiGraphics g, UUID who, int x, int y, int size, boolean here) {
		g.fill(x, y, x + size + 4, y + size + 4, Theme.BRASS_DARK);
		g.fill(x + 1, y + 1, x + size + 3, y + size + 3, 0xff0d0906);
		Faces.draw(g, who, x + 2, y + 2, size, here ? -1 : 0xff8d8378);
	}

	private void wantedRow(GuiGraphics g, JobsNet.Wanted w, int x, int y, int width, int h, boolean hot) {
		boolean me = w.who().equals(JobsClient.me());
		if (me) g.fill(x, y + 1, x + 2, y + h - 1, Theme.RED);
		framed(g, w.who(), x + 6, y + 5, 22, w.here());
		int right = Theme.textRight(g, Money.text(w.sum()), x + width - 6, y + 8, 90, me ? Theme.RED : Theme.GREEN);
		Theme.text(g, me ? "You!" : w.name(), x + 38, y + 8, width - 50 - right, Theme.TEXT);
		long half = w.lines().stream().mapToLong(l -> l.amount() / 2).sum();
		Theme.text(g, me ? "Survive " + Clock.text(w.left()) + ": " + Money.text(half) : w.here() ? Clock.text(w.left()) + " left" : "not here now", x + 38, y + 20, width - 44, me ? Theme.AMBER : Theme.DIM);
	}

	private void line(GuiGraphics g, JobsNet.Line l, int x, int y, int w, int h, boolean hot) {
		int right = Theme.textRight(g, Money.text(l.amount()), x + w - 5, y + 4, 80, l.id() == asking ? Theme.AMBER : Theme.GREEN);
		String by = l.mine() ? "You" : l.by().isEmpty() ? "Someone" : l.by();
		Theme.text(g, l.price() > 0 ? hot ? "Find out who it was" : "Someone. Who?" : by, x + 5, y + 4, w - 16 - right, l.price() > 0 ? Theme.AMBER : Theme.TEXT);
	}

	private void person(GuiGraphics g, JobsNet.Person p, int x, int y, int w, int h, boolean hot) {
		framed(g, p.who(), x + 4, y + 3, 14, p.here());
		Theme.text(g, p.name(), x + 28, y + 8, w - 90, p.here() ? Theme.TEXT : Theme.DIM);
		if (p.here()) { g.fill(x + w - 12, y + 10, x + w - 8, y + 14, Theme.GREEN); } else Theme.textRight(g, "away", x + w - 7, y + 8, 50, Theme.FAINT);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (list != null) feed();
		switch (page) {
			case POSTER -> {
				JobsNet.Wanted w = wanted();
				int h = posterHeight(), pw = Posters.width(h);
				if (w == null) { Theme.paragraph(g, "The hunt is over.", cx + 4, cy + 20, cw - 8, Theme.DIM); if (act != null) act.visible = false; return; }
				boolean me = w.who().equals(JobsClient.me());
				Posters.draw(g, new Face(Optional.of(w.who()), w.name(), w.sum(), w.left(), false, ""), cx + 2, cy, h);
				int x = cx + pw + 10, wide = cx + cw - x;
				long half = w.lines().stream().mapToLong(l -> l.amount() / 2).sum();
				long win = w.lines().stream().filter(l -> !l.mine()).mapToLong(JobsNet.Line::amount).sum();
				int y = cy + 2;
				y += Theme.paragraph(g, me ? "Run!" : w.here() ? "Here now" : "Not here", x, y, wide, me ? Theme.RED : w.here() ? Theme.GREEN : Theme.DIM) + 5;
				Theme.paragraph(g, me ? "If nobody catches you, " + Money.text(half) + " are yours." : win == 0 ? "Only you have paid. That is nothing for you to win." : "Catch them for " + Money.text(win) + ". They keep their things.", x, y, wide, Theme.DIM);
				if (me && act == null && w.lines().stream().anyMatch(l -> l.price() > 0)) Theme.textCenter(g, "Click on Someone to find out who", cx + cw / 2, cy + ch - 14, cw, Theme.DIM);
				if (act != null) { JobsNet.Line l = asked(); act.active = l != null && l.price() <= JobsClient.heads.money(); act.label(l == null ? "Gone" : act.active ? "Pay " + Money.text(l.price()) + " to know" : "It costs " + Money.text(l.price())); }
			}
			case WHO -> Theme.text(g, "Who has deserved it?", cx + 2, cy + 1, cw, Theme.DIM);
			case HOW_MUCH -> {
				Theme.card(g, cx, cy, cw, 38, false);
				boolean here = JobsClient.heads.people().stream().anyMatch(p -> p.who().equals(who) && p.here());
				framed(g, who, cx + 6, cy + 6, 22, here);
				Theme.text(g, name(), cx + 40, cy + 9, cw - 46, Theme.TEXT);
				JobsNet.Wanted w = wanted();
				Theme.text(g, w == null ? "nothing on this head yet" : "already " + Money.text(w.sum()), cx + 40, cy + 21, cw - 46, Theme.DIM);
				Theme.text(g, "I pay", cx + 2, cy + 51, 40, Theme.TEXT);
				hide.on = secret;
				show.on = !secret;
				long sum = sum(), money = JobsClient.heads.money();
				int y = cy + 110;
				boolean poor = sum > money, small = sum > 0 && sum < Bounty.LEAST;
				y += Theme.paragraph(g, small ? "At least " + Money.text(Bounty.LEAST) + ", please." : poor ? "You only have " + Money.text(money) + "." : "You have " + Money.text(money) + ".", cx + 2, y, cw - 4, small || poor ? Theme.RED : Theme.AMBER) + 3;
				String rules = "If they survive " + Clock.text(Bounty.TIME) + ", half of it is theirs. " + (secret ? "Only they can find out that it was you, for a quarter of it." : "Everybody can read your name.");
				if (cy + ch - 24 - y >= font.wordWrapHeight(net.minecraft.network.chat.Component.literal(rules), cw - 4) / 9 * 10) Theme.paragraph(g, rules, cx + 2, y, cw - 4, Theme.FAINT);
				act.active = sum >= Bounty.LEAST && !poor;
				act.label(sum >= Bounty.LEAST ? "Put " + Money.text(sum) + " on " + name() : "Put money on " + name());
			}
			default -> {}
		}
	}
}
