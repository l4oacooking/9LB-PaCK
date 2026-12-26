package dev.season.client.jobs;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.jobs.Board;
import dev.season.jobs.Goals;
import dev.season.jobs.Jobs;
import dev.season.jobs.JobsNet;
import dev.season.jobs.Kind;
import dev.season.jobs.Order;
import dev.season.jobs.Orders;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The app "Jobs": what the bank needs, what friends have ordered, and writing an order. */
final class JobsScreen extends AppScreen implements JobsClient.Hears {
	private enum Page { BANK, JOB, ORDERS, ORDER, CHOOSE, WRITE }

	private Page page = Page.BANK;
	private int job;
	private long order;
	private double scroll;
	private Rows<?> list;
	private Btn act, more;
	private final Btn[] offers = new Btn[3];
	/** When "take it back" was clicked for the first time, 0 = not yet. */
	private long sure;
	private final Once once = new Once();

	/** The order that is being written. */
	private ItemStack thing = ItemStack.EMPTY;
	private double bank = -1;
	private String search = "", count = "", pay = "";
	private ItemGrid grid;

	JobsScreen() { super(Jobs.APP, "Jobs"); }

	private void go(Page to) {
		if (list != null) scroll = list.scroll();
		sure = 0;
		boolean back = (page == Page.JOB && to == Page.BANK) || (page == Page.ORDER && to == Page.ORDERS);
		if (!back && (to == Page.BANK || to == Page.ORDERS)) scroll = 0;
		page = to;
		refresh();
	}

	@Override protected void back() {
		switch (page) {
			case JOB -> go(Page.BANK);
			case ORDER, CHOOSE -> go(Page.ORDERS);
			case WRITE -> go(Page.CHOOSE);
			default -> super.back();
		}
	}

	private Board.Job job() { return JobsClient.state.jobs().stream().filter(j -> j.id() == job && j.what() != null).findFirst().orElse(null); }
	private JobsNet.OrderView order() { return JobsClient.state.orders().stream().filter(o -> o.id() == order).findFirst().orElse(null); }
	private static int carries(Item item) { var me = net.minecraft.client.Minecraft.getInstance().player; return me == null ? 0 : Goals.carries(me.getInventory(), s -> Goals.plain(s) && s.is(item)); }
	private static long pay(Board.Job j) { return JobsClient.state.twice() ? j.pay() * 2 : j.pay(); }

	@Override public void hear(JobsNet.Say m) {
		once.answered();
		if (m.done()) { if (page == Page.JOB) go(Page.BANK); else if (page == Page.ORDER || page == Page.WRITE) { count = pay = ""; go(Page.ORDERS); } }
		sure = 0;
		say(m.text(), m.bad());
	}

	void price(JobsNet.Price m) { if (thing.is(m.item())) bank = m.bank(); }

	// ---- widgets ----

	@Override protected void build() {
		list = null;
		act = more = null;
		grid = null;
		int bottom = cy + ch;
		switch (page) {
			case BANK -> {
				int top = cy + tabs(0, i -> go(i == 0 ? Page.BANK : Page.ORDERS), "The bank", "Friends") + 19;
				Rows<Board.Job> r = rows(cx, top, cw, bottom - top, 33, this::jobRow, j -> { job = j.id(); go(Page.JOB); });
				r.empty = JobsClient.state.soon() > 0 ? "All done! The bank writes a new job every " + Clock.text(Board.REST) + "." : "The bank is writing your jobs. One moment.";
				list = r;
			}
			case ORDERS -> {
				int top = cy + tabs(1, i -> go(i == 0 ? Page.BANK : Page.ORDERS), "The bank", "Friends");
				Rows<JobsNet.OrderView> r = rows(cx, top, cw, bottom - top - 23, 33, this::orderRow, o -> { order = o.id(); go(Page.ORDER); });
				r.empty = "Nobody needs anything right now. Too lazy to dig sand? Order it: you put the money aside, and whoever brings the goods gets it.";
				list = r;
				mainButton(cx, bottom - 19, cw, 19, "Order something", () -> { search = ""; go(Page.CHOOSE); });
			}
			case JOB -> act = mainButton(cx, bottom - 20, cw, 20, "", () -> { Board.Job j = job(); if (j != null) once.send(new JobsNet.HandIn(j.id(), pay(j))); });
			case ORDER -> {
				JobsNet.OrderView o = order();
				if (o != null && o.mine()) act = dangerButton(cx, bottom - 20, cw, 20, "", this::takeBack);
				else {
					act = mainButton(cx, bottom - 20, cw, 20, "", () -> bring(true));
					more = button(cx, bottom - 43, cw, 19, "", () -> bring(false));
				}
			}
			case CHOOSE -> {
				Field f = field(cx + 44, cy, cw - 44, 17, "Search for a thing", 40);
				f.setValue(search);
				grid = addRenderableWidget(new ItemGrid(cx, cy + 22, cw, ch - 22, s -> { thing = s.copyWithCount(1); bank = -1; ClientNet.send(new JobsNet.AskPrice(thing.getItem())); go(Page.WRITE); }));
				grid.set(found());
				f.setResponder(s -> { if (s.equals(search)) return; search = s; grid.set(found()); grid.toTop(); });
				setInitialFocus(f);
			}
			case WRITE -> {
				int y = cy + 46, third = (cw - 4) / 3;
				Field n = numberField(cx + 58, y, cw - 58, 17, "how many");
				n.setValue(count);
				n.setResponder(s -> count = s);
				for (int i = 0; i < 3; i++) {
					int stacks = new int[] { 1, 5, 10 }[i];
					button(cx + i * (third + 2), y + 20, third, 15, thing.getMaxStackSize() == 1 ? "" + stacks : stacks == 1 ? "1 stack" : stacks + " stacks", () -> n.setValue("" + stacks * thing.getMaxStackSize()));
				}
				Field p = numberField(cx + 58, y + 42, cw - 58, 17, "for all of it");
				p.setValue(pay);
				p.setResponder(s -> pay = s);
				for (int i = 0; i < 3; i++) { int n1 = i; offers[i] = button(cx + i * (third + 2), y + 62, third, 15, "", () -> p.setValue("" + offer(n1))); }
				act = mainButton(cx, bottom - 20, cw, 20, "", () -> { if (wanted() > 0) once.send(new JobsNet.Post(thing.getItem(), (int) wanted(), offered())); });
				setInitialFocus(n);
			}
		}
		if (list != null) { feed(); list.scroll(scroll); }
	}

	@SuppressWarnings("unchecked") private void feed() {
		if (page == Page.BANK) ((Rows<Board.Job>) list).set(JobsClient.state.jobs().stream().filter(j -> j.what() != null).toList());
		if (page == Page.ORDERS) ((Rows<JobsNet.OrderView>) list).set(JobsClient.state.orders());
	}

	/** All things with this name; without a name what the player carries comes first. */
	private List<ItemStack> found() {
		String want = search.trim().toLowerCase(Locale.ROOT);
		Set<Item> all = new LinkedHashSet<>();
		if (want.isEmpty() && minecraft.player != null) for (ItemStack s : minecraft.player.getInventory().getNonEquipmentItems()) if (!s.isEmpty()) all.add(s.getItem());
		BuiltInRegistries.ITEM.forEach(all::add);
		List<ItemStack> out = new ArrayList<>();
		for (Item i : all) if (Orders.allowed(i)) {
			ItemStack s = new ItemStack(i);
			if (want.isEmpty() || s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(want)) out.add(s);
		}
		return out;
	}

	private long wanted() { return number(count, Order.MOST); }
	private long offered() { return number(pay, Money.MOST); }
	/** 0 if nothing useful is typed. */
	private static long number(String s, long most) { try { long n = Long.parseLong(s); return n > most ? 0 : n; } catch (NumberFormatException e) { return 0; } }

	/** Sums to choose from: if the bank buys it, about as much as its own jobs pay, or a little less or more. */
	private long offer(int i) {
		double worth = bank * wanted();
		if (worth <= 0) return new long[] { 100, 500, 1000 }[i];
		double exact = worth * new int[] { 2, 4, 8 }[i];
		long step = Math.max(5, (long) Math.pow(10, Math.floor(Math.log10(exact)) - 1));
		return Math.min(Money.MOST, (long) Math.ceil(exact / step) * step);
	}

	private void takeBack() {
		long now = Util.getMillis();
		if (sure == 0) sure = now; else if (now - sure > Once.DOUBLE) { once.send(new JobsNet.TakeBack(order)); sure = 0; }
	}

	private void bring(boolean all) {
		JobsNet.OrderView o = order();
		if (o == null) return;
		int n = amount(o, all);
		if (n > 0) once.send(new JobsNet.Bring(o.id(), n, o.order().payFor(n)));
	}

	private static int amount(JobsNet.OrderView o, boolean all) {
		int most = Math.min(carries(o.item()), o.order().left());
		return all ? most : Math.min(most, new ItemStack(o.item()).getMaxStackSize());
	}

	// ---- drawing ----

	/** @param big how many times as large as in the inventory */
	private static void thing(GuiGraphics g, ItemStack s, int x, int y, int size, float big) {
		ItemGrid.slot(g, x, y, size, false);
		g.pose().pushMatrix();
		g.pose().translate(x + size / 2f - 8 * big, y + size / 2f - 8 * big);
		g.pose().scale(big, big);
		g.renderFakeItem(s, 0, 0);
		g.pose().popMatrix();
	}

	private static String of(long n, long all) { return String.format(Locale.ROOT, "%,d of %,d", n, all); }
	private static String progress(Board.Job j) {
		int scale = j.what().scale();
		if (!j.what().what().startsWith("place/")) return of(j.progress() / scale, j.amount());
		return "%d:%02d of %d:%02d".formatted(j.progress() / 60, j.progress() % 60, j.amount() / 60, j.amount() % 60);
	}

	private void jobRow(GuiGraphics g, Board.Job j, int x, int y, int w, int h, boolean hot) {
		Kind k = j.what();
		thing(g, new ItemStack(Goals.icon(k)), x + 5, y + 6, 21, 1);
		Theme.text(g, j.text(), x + 32, y + 6, w - 37, Theme.TEXT);
		boolean twice = JobsClient.state.twice();
		int right = Theme.textRight(g, Money.text(pay(j)), x + w - 6, y + 19, 70, twice ? Theme.AMBER : Theme.GREEN), room = w - 32 - 6 - right - 8;
		boolean late = j.left() <= 10 * Clock.MINUTE;
		if (k.bring()) {
			int have = JobsClient.carries(j);
			boolean ready = have >= j.amount();
			Theme.text(g, ready ? "Ready to hand in" : late ? "Only " + Clock.text(j.left()) + " left" : have > 0 ? "You carry " + have : "Hand in", x + 32, y + 19, room, ready ? Theme.GREEN : late ? Theme.RED : Theme.DIM);
		} else {
			int bar = Math.min(room, 64);
			Theme.bar(g, x + 32, y + 20, bar, 5, (double) j.progress() / j.goal(), late ? Theme.RED : Theme.BRASS);
		}
	}

	private void orderRow(GuiGraphics g, JobsNet.OrderView o, int x, int y, int w, int h, boolean hot) {
		Order sum = o.order();
		thing(g, new ItemStack(o.item()), x + 5, y + 6, 21, 1);
		Theme.text(g, Orders.text(o.item(), sum.left()), x + 32, y + 6, w - 37, Theme.TEXT);
		int right = Theme.textRight(g, Money.text(sum.rest()), x + w - 6, y + 19, 90, Theme.GREEN), have = o.mine() ? 0 : carries(o.item());
		Theme.text(g, o.mine() ? "Your order" : have > 0 ? "You carry " + String.format(Locale.ROOT, "%,d", have) : "for " + o.by(), x + 32, y + 19, w - 46 - right, o.mine() ? Theme.BLUE : have > 0 ? Theme.GREEN : Theme.DIM);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (list != null) feed();
		switch (page) {
			case BANK -> {
				boolean twice = JobsClient.state.twice();
				long soon = JobsClient.state.soon();
				Theme.chip(g, cx, cy + 19, cw, 16, twice ? 0xff5a3d12 : Theme.CARD);
				if (twice) g.fill(cx + 1, cy + 19, cx + cw - 1, cy + 20, Theme.AMBER);
				Theme.textCenter(g, twice ? "Your first job today pays double" : soon > 0 ? "The next new job comes in " + Clock.text(soon) : "Tomorrow the first pays double again", cx + cw / 2, cy + 23, cw - 8, twice ? 0xffffd894 : Theme.DIM);
			}
			case JOB -> drawJob(g);
			case ORDER -> drawOrder(g);
			case CHOOSE -> Theme.text(g, "I need", cx + 2, cy + 5, 40, Theme.TEXT);
			case WRITE -> drawWrite(g);
			default -> {}
		}
	}

	private void drawJob(GuiGraphics g) {
		Board.Job j = job();
		if (j == null) {
			Theme.paragraph(g, "This job is no longer there.", cx + 4, cy + 20, cw - 8, Theme.DIM);
			act.visible = false;
			return;
		}
		Kind k = j.what();
		Theme.card(g, cx, cy, cw, 54, false);
		thing(g, new ItemStack(Goals.icon(k)), cx + 6, cy + 7, 40, 2);
		int y = cy + 9 + Theme.paragraph(g, j.text(), cx + 53, cy + 9, cw - 58, Theme.TEXT);
		Theme.text(g, Clock.text(j.left()) + " left", cx + 53, Math.max(y + 2, cy + 36), cw - 58, j.left() <= 10 * Clock.MINUTE ? Theme.RED : Theme.DIM);
		y = cy + 62;
		y += Theme.paragraph(g, k.hint(), cx + 2, y, cw - 4, Theme.DIM) + 8;
		boolean twice = JobsClient.state.twice();
		String sum = Money.text(pay(j));
		Theme.big(g, sum, cx + 2, y, 2, twice ? Theme.AMBER : Theme.GREEN);
		if (twice) {
			int x = cx + 2 + font.width(sum) * 2 + 8;
			Theme.text(g, "double today,", x, y - 1, cx + cw - x, Theme.AMBER);
			Theme.text(g, "usually " + Money.text(j.pay()), x, y + 9, cx + cw - x, Theme.DIM);
		}
		y += 26;
		long have = k.bring() ? Math.min(JobsClient.carries(j), j.amount()) : j.progress(), all = k.bring() ? j.amount() : j.goal();
		Theme.bar(g, cx + 2, y, cw - 4, 7, (double) have / all, have >= all ? Theme.GREEN : Theme.BRASS);
		Theme.text(g, k.bring() ? "You carry " + of(have, all) : progress(j), cx + 2, y + 11, cw - 4, Theme.TEXT);
		act.active = k.bring() && have >= all;
		act.visible = k.bring();
		act.label(have >= all ? "Hand in for " + sum : all - have + " still missing");
		if (!k.bring()) Theme.paragraph(g, "The bank counts by itself and pays as soon as you are done.", cx + 2, cy + ch - 21, cw - 4, Theme.FAINT);
	}

	private void drawOrder(GuiGraphics g) {
		JobsNet.OrderView o = order();
		if (o == null) {
			Theme.paragraph(g, "This order is done or was taken back.", cx + 4, cy + 20, cw - 8, Theme.DIM);
			if (act != null) act.visible = false;
			if (more != null) more.visible = false;
			return;
		}
		Order sum = o.order();
		Theme.card(g, cx, cy, cw, 54, false);
		thing(g, new ItemStack(o.item()), cx + 6, cy + 7, 40, 2);
		int y = cy + 9 + Theme.paragraph(g, Orders.text(o.item(), sum.left()), cx + 53, cy + 9, cw - 58, Theme.TEXT);
		Theme.text(g, o.mine() ? "Your order" : "for " + o.by(), cx + 53, Math.max(y + 2, cy + 36), cw - 58, o.mine() ? Theme.BLUE : Theme.DIM);
		y = cy + 63;
		Theme.big(g, Money.text(sum.rest()), cx + 2, y, 2, Theme.GREEN);
		y += 22;
		y += Theme.paragraph(g, each((double) sum.rest() / sum.left(), o.bank()), cx + 2, y, cw - 4, Theme.DIM) + 6;
		if (o.delivered() > 0) {
			Theme.bar(g, cx + 2, y, cw - 4, 5, (double) o.delivered() / o.count(), Theme.BRASS);
			Theme.text(g, of(o.delivered(), o.count()) + " delivered", cx + 2, y + 8, cw - 4, Theme.DIM);
		}
		if (o.mine()) {
			if (cy + ch - 26 - y > 50) Theme.paragraph(g, (o.delivered() > 0 ? "What was brought is in your pockets. " : "Nobody has brought anything yet. ") + "Everything comes straight to you, also while you are away.", cx + 2, y + (o.delivered() > 0 ? 24 : 0), cw - 4, Theme.FAINT);
			if (act != null) act.label(sure > 0 ? "Sure? Click again" : "Take it back, " + Money.text(sum.rest()) + " return");
			return;
		}
		if (act == null || more == null) return;
		int all = amount(o, true), stack = amount(o, false);
		act.active = all > 0;
		act.label(all == 0 ? "You do not carry any" : "Bring " + String.format(Locale.ROOT, "%,d", all) + " for " + Money.text(sum.payFor(all)));
		more.visible = stack > 0 && stack < all;
		if (more.visible) more.label("Only " + stack + " for " + Money.text(sum.payFor(stack)));
	}

	private static String each(double mine, double bank) {
		return cents(mine) + " a piece" + (bank > 0 ? ", the bank pays " + cents(bank) : ", the bank does not buy it");
	}

	private static String cents(double d) { return d >= 100 || d == Math.rint(d) ? Money.text(Math.round(d)) : String.format(Locale.ROOT, "$%.2f", d); }

	private void drawWrite(GuiGraphics g) {
		long n = wanted(), sum = offered(), money = JobsClient.state.money();
		Theme.card(g, cx, cy, cw, 38, false);
		thing(g, thing, cx + 6, cy + 5, 28, 1.5f);
		Theme.text(g, thing.getHoverName().getString(), cx + 41, cy + 9, cw - 46, Theme.TEXT);
		Theme.text(g, bank < 0 ? "" : bank == 0 ? "The bank does not buy it" : "The bank pays " + cents(bank), cx + 41, cy + 21, cw - 46, Theme.DIM);
		int y = cy + 46;
		Theme.text(g, "I need", cx + 2, y + 5, 54, Theme.TEXT);
		Theme.text(g, "I pay", cx + 2, y + 47, 54, Theme.TEXT);
		for (int i = 0; i < 3; i++) offers[i].label(Money.text(offer(i)));
		y += 83;
		String s = n > 0 && sum > 0 ? "That is " + cents((double) sum / n) + " a piece." : "You have " + Money.text(money) + ".";
		boolean poor = sum > money;
		if (poor) s = "You only have " + Money.text(money) + ".";
		if (!count.isEmpty() && n == 0) s = "Between 1 and " + String.format(Locale.ROOT, "%,d", Order.MOST) + " pieces, please.";
		Theme.text(g, s, cx + 2, y, cw - 4, poor || !count.isEmpty() && n == 0 ? Theme.RED : Theme.AMBER);
		String rules = "Friends may bring a part and get a part of it. Whatever is not paid yet you can take back.";
		if (cy + ch - 21 - y - 12 >= font.wordWrapHeight(Component.literal(rules), cw - 4) / 9 * 10) Theme.paragraph(g, rules, cx + 2, y + 12, cw - 4, Theme.FAINT);
		act.active = n > 0 && sum > 0 && !poor;
		act.label(sum > 0 ? "Put " + Money.text(sum) + " aside and order" : "Order");
	}
}
