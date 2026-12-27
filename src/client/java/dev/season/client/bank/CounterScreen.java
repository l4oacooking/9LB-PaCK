package dev.season.client.bank;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.bank.BankNet;
import dev.season.bank.BankNet.Counter;
import dev.season.bank.BankNet.Line;
import dev.season.bank.BankNet.Rate;
import dev.season.bank.BankNet.Why;
import dev.season.bank.Curve;
import dev.season.bank.Rates;
import dev.season.bank.Teller;
import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The menu of the bank counter: your things on the left, the chosen one with its price curve on the right, everything at once below. */
final class CounterScreen extends PanelScreen {
	private static final Identifier GRILLE = Season.id("textures/gui/bank/grille.png");
	private static final int ROW = 24, COINS = 10, FLIGHT = 700, GAP = 45;

	private Counter state;
	private Item chosen;
	private Why chosenWhy;
	private int chosenRow;
	private Rows<Line> list;
	private Btn everything;
	/** Until when the question behind "Everything" stands, and since when. */
	private long sure, asked;
	/** No sale before this time: one is on its way, or another thing has just moved under the mouse, and the second click of a double click must not sell that. */
	private long wait;
	private int detailX, detailW, bodyH;
	private BankNet.Say told;
	private long toldUntil;
	private long coinsFrom = -10_000;
	private double shownBalance;
	private long lastFrame;

	CounterScreen(Counter state) { super("Bank counter", 404, 242); this.state = state; shownBalance = state.balance(); choose(); }

	BlockPos pos() { return state.pos(); }

	void show(Counter next) {
		state = next;
		choose();
		refresh();
	}

	/** What the teller says is shown beside the big button, not over it. Coins fly to the balance. */
	void answered(BankNet.Say m) {
		told = m;
		wait = 0;
		toldUntil = Util.getMillis() + 5000;
		if (m.coins() <= 0) return;
		coinsFrom = Util.getMillis();
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, .7f, .3f));
	}

	/** Keeps the choice; when the thing is sold out, the next in the list is chosen. */
	private void choose() {
		List<Line> l = state.lines();
		for (int i = 0; i < l.size(); i++) if (l.get(i).item() == chosen && l.get(i).why() == chosenWhy) { chosenRow = i; return; }
		chosenRow = Math.clamp(chosenRow, 0, Math.max(0, l.size() - 1));
		wait = Util.getMillis() + Draw.DOUBLE;
		chosen = l.isEmpty() ? null : l.get(chosenRow).item();
		chosenWhy = l.isEmpty() ? null : l.get(chosenRow).why();
	}

	private Line line() { return chosen == null || chosenRow >= state.lines().size() ? null : state.lines().get(chosenRow); }
	private Rate rate(Item item) {
		Rates.Form f = Rates.form(item);
		return f == null ? null : state.rates().stream().filter(r -> r.thing().equals(f.thing().id())).findFirst().orElse(null);
	}

	@Override public void removed() { super.removed(); ClientNet.send(new BankNet.Leave(state.pos())); }

	/** Every sale builds the menu again; the focus must not jump to a button then. */
	@Override protected void setInitialFocus() {}

	@Override protected void build() {
		double scroll = list == null ? 0 : list.scroll();
		boolean bottom = state.everything() > 0;
		bodyH = ch - 24;
		int listW = state.lines().isEmpty() ? cw : Math.max(120, (cw - 6) * 54 / 100);
		detailX = cx + listW + 6;
		detailW = cw - listW - 6;
		int under = state.lines().isEmpty() ? 50 : 0;
		list = rows(cx, cy + under, listW, bodyH - under, ROW, this::row, l -> { chosen = l.item(); chosenWhy = l.why(); choose(); sure = 0; refresh(); });
		list.empty = "Your pockets are empty. The bank buys raw things: ores, logs, crops, fish, stone and what mobs drop. The app Bank on your phone has all prices.";
		list.set(state.lines());
		list.scroll(scroll);
		Line l = line();
		if (l != null && l.why() == Why.BUYS) {
			int y = cy + bodyH - 40, stack = Math.min(l.count(), new net.minecraft.world.item.ItemStack(l.item()).getMaxStackSize());
			if (l.count() > stack) {
				button(detailX + 4, y, detailW - 8, 17, "Sell " + stack + " for " + Teller.text(l.stackWorth()), () -> sell(Optional.of(l.item()), false, l.stackWorth()));
				mainButton(detailX + 4, y + 19, detailW - 8, 17, "All " + l.count() + " for " + Teller.text(l.allWorth()), () -> sell(Optional.of(l.item()), true, l.allWorth()));
			} else mainButton(detailX + 4, y + 19, detailW - 8, 17, (stack == 1 ? "Sell it for " : "Sell " + stack + " for ") + Teller.text(l.stackWorth()), () -> sell(Optional.of(l.item()), false, l.stackWorth()));
		}
		int w = Math.min(cw * 56 / 100, 216);
		everything = button(cx + cw - w, cy + ch - 19, w, 19, "", this::everything);
		everything.visible = everything.active = bottom;
	}

	/** Asks once more, because it empties the pockets. */
	private void everything() {
		long now = Util.getMillis();
		if (now > sure) { asked = now; sure = now + 5000; return; }
		if (now - asked < Draw.DOUBLE) return;
		sure = 0;
		sell(Optional.empty(), true, state.everything());
	}

	private void sell(Optional<Item> what, boolean all, long seen) {
		if (Util.getMillis() < wait) return;
		wait = Util.getMillis() + 2000;
		ClientNet.send(new BankNet.Sell(state.pos(), what, all, seen));
	}

	private void row(GuiGraphics g, Line l, int x, int y, int w, int h, boolean hot) {
		boolean on = l.item() == chosen && l.why() == chosenWhy, buys = l.why() == Why.BUYS;
		if (on) Theme.outline(g, x, y, w, h, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
		Draw.item(g, l.item(), x + 4, y + 4);
		String n = "" + l.count();
		if (l.count() > 1) g.drawString(font, n, x + 22 - font.width(n), y + 13, 0xffffffff, true);
		int left = x + 26, right = x + w - 6;
		if (!buys) {
			Theme.text(g, Rates.name(l.item()), left, y + 3, right - left, Theme.DIM);
			Theme.text(g, l.why() == Why.CRAFTED ? "Sell this in a shop" : "Named or enchanted: sell it in a shop", left, y + 13, right - left, Theme.FAINT);
			g.fill(x + 3, y + 3, x + 21, y + 21, 0x80251b14);
			return;
		}
		double part = part(l);
		int used = Theme.textRight(g, Teller.text(l.allWorth()), right, y + 3, 70, Theme.GREEN);
		Theme.text(g, Rates.name(l.item()), left, y + 3, right - left - used - 5, on ? Theme.BRASS_LIGHT : Theme.TEXT);
		int pw = Theme.textRight(g, Draw.percent(part), right, y + 13, 40, Draw.color(part));
		Theme.text(g, Teller.text(l.one()) + (l.count() > 1 ? " each" : ""), left, y + 13, right - left - pw - 5, Theme.DIM);
	}

	/** The price of the next one compared with the usual price; 2 while the bank needs it. */
	private double part(Line l) { return l.one() / Math.max(1, Rates.form(l.item()).thing().piecePrice() * Rates.form(l.item()).pieces() * Curve.DOLLAR); }

	@Override protected void frame(GuiGraphics g, int mouseX, int mouseY) {
		super.frame(g, mouseX, mouseY);
		long now = Util.getMillis();
		double step = Math.clamp((now - lastFrame) / 180.0, 0, 1);
		lastFrame = now;
		// The balance waits for the first coin and then counts up.
		if (now > coinsFrom + FLIGHT - 150) shownBalance = Math.abs(state.balance() - shownBalance) < 1 ? state.balance() : shownBalance + (state.balance() - shownBalance) * step;
		String money = Money.text(Math.round(shownBalance));
		int right = px + pw - 13, mw = font.width(money);
		Theme.text(g, money, right - mw, py + 12, mw + 6, Theme.TEXT);
		Draw.coin(g, right - mw - 14, py + 10, 11);
		int from = px + 18 + font.width(getTitle().getString()), to = right - mw - 20;
		for (int x = from; x + 16 <= to; x += 16) g.blit(RenderPipelines.GUI_TEXTURED, GRILLE, x, py + 11, 0, 0, 16, 9, 16, 9);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		boolean ask = Util.getMillis() < sure;
		everything.label(ask ? "Really sell it all for " + Teller.text(state.everything()) + "?" : "Everything for " + Teller.text(state.everything()));
		everything.kind = ask ? Btn.Kind.DANGER : Btn.Kind.QUIET;
		int by = cy + ch - 19, bw = cw - (everything.visible ? everything.getWidth() + 8 : 0);
		String note = state.owes() > 0 ? "The first " + Money.text(state.owes()) + " go to your loan." : state.lines().stream().anyMatch(l -> l.why() == Why.BUYS && Rates.form(l.item()).thing().rare()) ? "Without your rare finds."
			: state.cents() > Curve.DOLLAR / 100 ? "Your cents, " + Teller.text(state.cents()) + ", count next time." : "Prices fall with every sale and are back after 5 game days.";
		if (Util.getMillis() < toldUntil) note(g, told.text(), cx, by, bw, told.bad() ? Theme.RED : Theme.GREEN); else note(g, note, cx, by, bw, state.owes() > 0 ? Theme.AMBER : Theme.FAINT);
		Line l = line();
		if (l == null) {
			// Nothing to sell: what the bank would like to see.
			Item[] wish = {Items.RAW_IRON, Items.OAK_LOG, Items.SALMON, Items.WHEAT, Items.ENDER_PEARL};
			int n = Math.min(wish.length, (cw + 6) / 46);
			for (int i = 0; i < n; i++) Draw.tray(g, wish[i], cx + (cw - n * 46 + 6) / 2 + i * 46, cy + 8);
			return;
		}
		Theme.card(g, detailX, cy, detailW, bodyH, false);
		int x = detailX + 6, w = detailW - 12, y = cy + 6;
		Draw.tray(g, l.item(), x, y);
		int tx = x + 45, tw = w - 45;
		List<net.minecraft.util.FormattedCharSequence> name = font.split(net.minecraft.network.chat.FormattedText.of(Rates.name(l.item())), tw);
		for (int i = 0; i < Math.min(2, name.size()); i++) g.drawString(font, name.get(i), tx, y + 1 + i * 10, Theme.TEXT, false);
		int ty = y + 3 + Math.min(2, name.size()) * 10;
		if (l.why() != Why.BUYS) {
			Theme.text(g, "For a shop", tx, ty, tw, Theme.AMBER);
			Theme.paragraph(g, l.why() == Why.CRAFTED ? "The bank only buys raw things: ores, logs, crops, stone, what mobs drop. Sell this in a shop: put up a shop item and set your own price." : "This one has a name or magic on it. It is worth more to a friend: sell it in a shop.", x, y + 48, w, Theme.DIM);
			return;
		}
		double part = part(l);
		Theme.text(g, Teller.text(l.one()) + (l.count() > 1 ? " each" : ""), tx, ty, tw, Draw.color(part));
		Rate r = rate(l.item());
		if (y + 3 + Math.min(2, name.size()) * 10 + 18 <= y + 42) Theme.text(g, r != null && r.wanted() ? "double now!" : part > .995 ? "usual price" : Draw.percent(part) + " of usual", tx, ty + 10, tw, r != null && r.wanted() ? Theme.BRASS_LIGHT : Theme.FAINT);
		int top = y + 46, bottom = cy + bodyH - (l.count() > stack(l) ? 44 : 25), h = bottom - top - 11;
		if (r == null || h < 14) return;
		curve(g, l, r, x, top, w, h);
		Theme.text(g, (l.count() > 1 ? "After all of it: " : "After this one: ") + Draw.percent(after(l, r)), x, bottom - 9, w, Theme.FAINT);
		if (mouseX >= x && mouseX < x + w && mouseY >= top && mouseY < top + h) g.setTooltipForNextFrame(font, List.of(Component.literal("The price falls with everything players sell here,"), Component.literal("stays down for 2 game days and is back after 5.")),
			Optional.empty(), mouseX, mouseY);
	}

	private static int stack(Line l) { return Math.min(l.count(), new net.minecraft.world.item.ItemStack(l.item()).getMaxStackSize()); }

	private static double after(Line l, Rate r) { return Curve.part(r.sold() + (double) l.count() * Rates.form(l.item()).pieces(), r.depth()) * (r.wanted() ? 2 : 1); }

	/** The bank's price curve: what is sold already is dark, what this player would sell shines. */
	private void curve(GuiGraphics g, Line l, Rate r, int x, int y, int w, int h) {
		double from = r.sold(), to = from + (double) l.count() * Rates.form(l.item()).pieces(), end = Math.max(r.depth() * 2.2, to * 1.12);
		g.fill(x, y, x + w, y + h, 0xff120d0a);
		Draw.dots(g, x, y + h / 2, w, Theme.LINE);
		Draw.area(g, x, y + 2, w, h - 2, 1, i -> Curve.part(i * end, r.depth()), i -> i * end >= from && i * end <= to ? Theme.BRASS_LIGHT : Theme.BRASS_DARK, i -> i * end < from ? 0x50503a24 : i * end <= to ? 0x90c9a24b : 0x282f5d46);
		int here = x + (int) Math.round(Math.min(1, from / end) * (w - 1)), hy = y + h - 1 - (int) Math.round((h - 3) * Curve.part(from, r.depth()));
		g.fill(here, hy, here + 1, y + h, Theme.TEXT);
		Theme.chip(g, Math.clamp(here - 2, x, x + w - 5), Math.max(y, hy - 2), 5, 5, Theme.TEXT);
	}

	private void note(GuiGraphics g, String s, int x, int y, int w, int color) {
		if (w < 40) return;
		var lines = font.split(net.minecraft.network.chat.FormattedText.of(s), w);
		int top = y + (19 - Math.min(2, lines.size()) * 10) / 2 + 1;
		for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), x, top + i * 10, color, false);
	}

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		long t = Util.getMillis() - coinsFrom;
		if (t > FLIGHT + COINS * GAP) return;
		int fx = detailX + detailW / 2, fy = cy + bodyH - 20, tx = px + pw - 24 - font.width(Money.text(state.balance())), ty = py + 10;
		for (int i = 0; i < COINS; i++) {
			double p = (double) (t - i * GAP) / FLIGHT;
			if (p <= 0 || p >= 1) continue;
			double e = p * p * (3 - 2 * p), side = Math.sin(i * 2.4) * 26 * Math.sin(p * Math.PI);
			Draw.coin(g, (int) (fx + (tx - fx) * e + side), (int) (fy + (ty - fy) * e - 18 * Math.sin(p * Math.PI)), 11);
		}
	}
}
