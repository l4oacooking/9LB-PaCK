package dev.season.client.bank;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.bank.BankNet;
import dev.season.bank.BankNet.Account;
import dev.season.bank.BankNet.Person;
import dev.season.bank.BankNet.Rate;
import dev.season.bank.Curve;
import dev.season.bank.Loan;
import dev.season.bank.PhoneBank;
import dev.season.bank.Rates;
import dev.season.bank.Teller;
import dev.season.bank.Thing;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The app "Bank": the account, sending money, all prices, the loan and who is richest. */
final class BankScreen extends AppScreen {
	private enum Page {
		ACCOUNT("Your account"), SEND("Send money"), PRICES("Prices"), LOAN("Loan"), RICH("The richest");
		final String title;
		final Identifier icon = Season.id("textures/gui/bank/tab_" + name().toLowerCase(Locale.ROOT) + ".png");
		Page(String title) { this.title = title; }
	}
	private static final Identifier NOTE = Season.id("textures/gui/bank/note.png");
	private static final List<String> KINDS = List.of("", "ores", "stone", "wood", "crops", "animals", "mobs", "rare");
	private static final List<String> KIND_NAMES = List.of("Everything", "Ores and metals", "Stone and earth", "Wood", "Crops and plants", "Meat, fish and animals", "From monsters", "Rare finds");
	private static final List<Item> KIND_ICONS = List.of(Items.CHEST, Items.RAW_IRON, Items.COBBLESTONE, Items.OAK_LOG, Items.WHEAT, Items.SALMON, Items.BONE, Items.WITHER_SKELETON_SKULL);
	private static final int TABS = 22;

	/** The page stays when the phone is closed and opened again. */
	private static Page page = Page.ACCOUNT;
	private UUID friend;
	private Thing thing;
	private String amount = "", search = "", kind = "";
	/** Pressed once; the second press does it. */
	private boolean sure;
	/** Since when the question stands, and until when an answer of the bank is awaited. */
	private long asked, wait;
	private double scroll;
	private Rows<?> list;
	private Field typing;
	/** The cursor belongs in the field on this page. */
	private boolean write;
	private double shownBalance = -1;
	private long lastFrame;

	BankScreen() { super(PhoneBank.APP, "Bank"); }

	/** The account or the loan has changed. Text being typed stays, because it is kept in a field and put back, and so does the cursor. */
	void changed() {
		int cursor = typing != null && typing.isFocused() ? typing.getCursorPosition() : -1;
		refresh();
		if (cursor < 0 || typing == null) return;
		setFocused(typing);
		typing.moveCursorTo(cursor, false);
	}

	void answered(BankNet.Say m) { sure = false; wait = 0; if (!m.bad()) { amount = ""; if (page == Page.SEND) friend = null; typing = null; } refresh(); }

	private Account account() { return BankClient.account; }

	private void ask() { sure = true; asked = Util.getMillis(); refresh(); }
	/** After the question only, and once. */
	private void send(CustomPacketPayload message) {
		long now = Util.getMillis();
		if (now - asked < Draw.DOUBLE || now < wait) return;
		wait = now + 2000;
		ClientNet.send(message);
	}

	@Override protected void back() {
		if (friend != null || thing != null) { friend = null; thing = null; amount = ""; sure = false; refresh(); }
		else super.back();
	}

	private void go(Page to) {
		page = to;
		friend = null;
		thing = null;
		amount = "";
		sure = false;
		scroll = 0;
		list = null;
		refresh();
	}

	@Override protected void build() {
		if (list != null) scroll = list.scroll();
		list = null;
		typing = null;
		write = false;
		int w = (cw - 8) / 5;
		for (Page p : Page.values()) button(cx + p.ordinal() * (w + 2), cy, w, 19, "", () -> go(p)).on = p == page;
		if (account() == null) return;
		switch (page) {
			case ACCOUNT -> buildAccount();
			case SEND -> { if (friend == null) buildFriends(); else buildSend(); }
			case PRICES -> { if (thing == null) buildPrices(); }
			case LOAN -> buildLoan();
			case RICH -> buildRich();
		}
		if (list != null) list.scroll(scroll);
	}

	/** The game would otherwise jump to the first tab after every key that builds the page again. */
	@Override protected void setInitialFocus() { if (write && typing != null) setInitialFocus(typing); }

	private int top() { return cy + TABS + 3; }
	private int bottom() { return cy + ch; }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Theme.textRight(g, page.title, px + pw - 13, py + 15, cw - 60, Theme.DIM);
		if (account() == null) { Theme.textCenter(g, "Asking the bank...", cx + cw / 2, cy + ch / 2, cw, Theme.FAINT); return; }
		switch (page) {
			case ACCOUNT -> drawAccount(g);
			case SEND -> { if (friend != null) drawSend(g); else Theme.text(g, "Who gets it?", cx + 1, top(), cw, Theme.FAINT); }
			case PRICES -> { if (thing != null) drawThing(g, mouseX, mouseY); }
			case LOAN -> drawLoan(g);
			case RICH -> Theme.text(g, "New every game day, without loans.", cx + 1, bottom() - 9, cw, Theme.FAINT);
		}
	}

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		int w = (cw - 8) / 5;
		for (Page p : Page.values()) {
			int x = cx + p.ordinal() * (w + 2);
			g.blit(RenderPipelines.GUI_TEXTURED, p.icon, x + (w - 16) / 2, cy + 2, 0, 0, 16, 16, 16, 16);
			if (mouseX >= x && mouseX < x + w && mouseY >= cy && mouseY < cy + 19) g.setTooltipForNextFrame(font, Component.literal(p.title), mouseX, mouseY);
		}
		if (page == Page.PRICES && thing == null && account() != null) {
			int cell = cw / KINDS.size(), y = top() + 20;
			for (int i = 0; i < KINDS.size(); i++) {
				int x = cx + i * cell;
				Draw.item(g, KIND_ICONS.get(i), x + (cell - 18) / 2, y + 1);
				if (mouseX >= x && mouseX < x + cell - 2 && mouseY >= y && mouseY < y + 18) g.setTooltipForNextFrame(font, Component.literal(KIND_NAMES.get(i)), mouseX, mouseY);
			}
		}
	}

	// ---- account ----

	private int wishH() { return account().wish().isEmpty() ? 0 : 27; }
	private int loanH() { return account().owes() > 0 ? 18 : 0; }

	private void buildAccount() {
		int y = top() + 57 + wishH();
		if (account().owes() > 0) { button(cx, y, cw, 16, "Loan: " + Money.text(account().owes()) + " to go", () -> go(Page.LOAN)); y += loanH(); }
		Rows<Money.Entry> r = rows(cx, y + 11, cw, bottom() - y - 11, 22, (g, e, x, ry, w, h, hot) -> {
			String sum = (e.amount() > 0 ? "+" : "") + Money.text(e.amount());
			int used = Theme.textRight(g, sum, x + w - 5, ry + 3, 80, e.amount() < 0 ? Theme.RED : e.amount() > 0 ? Theme.GREEN : Theme.DIM);
			Theme.text(g, e.why(), x + 5, ry + 3, w - used - 16, Theme.TEXT);
			long ago = account().now() - e.at();
			Theme.text(g, ago < Clock.MINUTE ? "just now" : Clock.text(ago) + " ago", x + 5, ry + 13, w - 12, Theme.FAINT);
		}, null);
		r.empty = "Nothing has come or gone yet. Put up a bank counter (planks and copper or stone) and sell raw things there.";
		r.set(account().history());
		list = r;
	}

	private void drawAccount(GuiGraphics g) {
		Account a = account();
		int y = top();
		g.blit(RenderPipelines.GUI_TEXTURED, NOTE, cx, y, 0, 0, Math.min(cw, 188), 52, 188, 52);
		long now = Util.getMillis();
		double step = Math.clamp((now - lastFrame) / 160.0, 0, 1);
		lastFrame = now;
		shownBalance = shownBalance < 0 || Math.abs(a.balance() - shownBalance) < 1 ? a.balance() : shownBalance + (a.balance() - shownBalance) * step;
		String money = Money.text(Math.round(shownBalance));
		float scale = Math.min(2, 124f / Math.max(1, font.width(money)));
		int w = Math.min(cw, 188);
		Theme.big(g, money, cx + 48, (int) (y + 25 - 4 * scale), scale, 0xff20301f);
		Theme.text(g, "Earned so far " + Money.text(a.earned()), cx + 48, y + 36, w - 60, 0xff4c6047);
		y += 57;
		if (wishH() > 0) {
			Thing t = Rates.TABLE.thing(a.wish());
			Theme.card(g, cx, y, cw, 24, false);
			Theme.outline(g, cx, y, cw, 24, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
			if (t != null) {
				Draw.item(g, Rates.main(t), cx + 4, y + 4);
				Theme.text(g, "The bank needs " + Rates.title(t), cx + 25, y + 3, cw - 30, Theme.BRASS_LIGHT);
				Theme.text(g, "Double price, " + Clock.text(a.wishLeft()) + " left", cx + 25, y + 13, cw - 30, Theme.DIM);
			}
			y += wishH();
		}
		Theme.text(g, "What came and went", cx + 1, y + loanH() + 1, cw, Theme.FAINT);
	}

	// ---- send ----

	private List<Person> friends() { return account().people().stream().filter(p -> !p.id().equals(minecraft.player.getUUID())).sorted((a, b) -> a.online() != b.online() ? a.online() ? -1 : 1 : a.name().compareToIgnoreCase(b.name())).toList(); }

	private void buildFriends() {
		Rows<Person> r = rows(cx, top() + 12, cw, bottom() - top() - 12, 24, (g, p, x, y, w, h, hot) -> {
			Draw.face(g, p.id(), x + 5, y + 4, 16);
			Theme.text(g, p.name(), x + 27, y + 3, w - 34, hot ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.text(g, p.online() ? "Playing now" : "Away, gets it anyway", x + 27, y + 13, w - 34, p.online() ? Theme.GREEN : Theme.FAINT);
		}, p -> { friend = p.id(); sure = false; refresh(); });
		r.empty = "Nobody else has been in this world yet. Friends appear here as soon as they join.";
		r.set(friends());
		list = r;
	}

	private String friendName() { return account().people().stream().filter(p -> p.id().equals(friend)).map(Person::name).findFirst().orElse("?"); }

	private void buildSend() {
		int y = top() + 44;
		typing = numberField(cx, y, cw, 20, "How many dollars?");
		typing.setValue(amount);
		typing.setResponder(this::typed);
		long all = account().balance();
		long[] quick = {10, 100, 1000, all};
		int w = (cw - 6) / 4;
		for (int i = 0; i < 4; i++) {
			long q = quick[i];
			Btn b = button(cx + i * (w + 2), y + 24, w, 15, i == 3 ? "All" : Money.text(q), () -> { amount = "" + q; sure = false; refresh(); });
			b.active = q > 0 && q <= all;
		}
		sendButtons(y + 60);
		write = true;
	}

	private void sendButtons(int y) {
		if (sure) {
			mainButton(cx, y, cw, 20, "Yes, send " + Money.text(number()), () -> send(new BankNet.Send(friend, number())));
			button(cx, y + 23, cw, 17, "No, wait", () -> { sure = false; refresh(); });
		} else mainButton(cx, y, cw, 20, "Send", () -> { if (number() > 0 && number() <= account().balance()) ask(); else say(number() <= 0 ? "Type how much to send" : "You only have " + Money.text(account().balance()), true); });
	}

	/** Another amount has to be confirmed again. */
	private void typed(String s) {
		if (s.equals(amount)) return;
		amount = s;
		if (sure) { sure = false; changed(); }
	}

	private long number() { try { return Long.parseLong(amount); } catch (NumberFormatException e) { return 0; } }

	private void drawSend(GuiGraphics g) {
		int y = top();
		Theme.card(g, cx, y, cw, 38, false);
		Draw.face(g, friend, cx + 7, y + 7, 24);
		Theme.text(g, "To", cx + 40, y + 6, cw - 46, Theme.FAINT);
		Theme.big(g, Theme.font().plainSubstrByWidth(friendName(), (int) ((cw - 50) / 1.3)), cx + 40, y + 17, 1.3f, Theme.TEXT);
		long left = account().balance() - number();
		Theme.text(g, sure ? "Friends may not give it back." : left >= 0 ? "You keep " + Money.text(left) : "That is more than you have", cx + 1, y + 88, cw, left < 0 ? Theme.RED : sure ? Theme.AMBER : Theme.DIM);
	}

	// ---- prices ----

	private void buildPrices() {
		int y = top();
		typing = field(cx, y, cw, 17, "Search", 30);
		typing.setValue(search);
		typing.setResponder(s -> { search = s; if (list != null) fill(); });
		int cell = cw / KINDS.size();
		for (int i = 0; i < KINDS.size(); i++) {
			String k = KINDS.get(i);
			button(cx + i * cell, y + 20, cell - 2, 18, "", () -> { kind = k; scroll = 0; list = null; refresh(); }).on = k.equals(kind);
		}
		Rows<Thing> r = rows(cx, y + 41, cw, bottom() - y - 41, 24, (g, t, x, ry, w, h, hot) -> {
			double part = part(t);
			byte[] curve = curve(t);
			Draw.item(g, Rates.main(t), x + 4, ry + 4);
			int right = x + w - 5, pw = Theme.textRight(g, Teller.text(Draw.micros(t.price() * part)), right, ry + 3, 60, Theme.TEXT);
			Theme.text(g, Rates.title(t), x + 25, ry + 3, w - 34 - pw, hot || wanted(t) ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.textRight(g, Draw.percent(part), right, ry + 13, 40, Draw.color(part));
			if (curve.length > 0) Draw.history(g, curve, right - 74, ry + 13, 44, 8, wanted(t) ? 2 : 1, Draw.color(part)); else g.fill(right - 74, ry + 13, right - 30, ry + 14, 0x608fc46a);
			Theme.text(g, wanted(t) ? "Needed now!" : t.rare() ? "Rare find" : "Usual " + Teller.text(Draw.micros(t.price())), x + 25, ry + 13, w - 108, wanted(t) ? Theme.AMBER : Theme.FAINT);
		}, t -> { scroll = list.scroll(); thing = t; list = null; refresh(); });
		r.empty = "The bank does not buy that. It takes raw things only; everything crafted sells in a shop.";
		list = r;
		fill();
	}

	@SuppressWarnings("unchecked") private void fill() {
		String s = search.toLowerCase(Locale.ROOT).strip();
		((Rows<Thing>) list).set(Rates.TABLE.things().stream().filter(t -> (kind.isEmpty() || t.kind().equals(kind)) && (s.isEmpty() || matches(t, s)))
			.sorted(java.util.Comparator.comparing((Thing t) -> !wanted(t))).toList());
	}

	/** Also finds a thing by its other forms: "nugget", "red wool". */
	private static boolean matches(Thing t, String s) {
		if (Rates.title(t).toLowerCase(Locale.ROOT).contains(s)) return true;
		return forms(t).stream().anyMatch(i -> Rates.name(i).toLowerCase(Locale.ROOT).contains(s));
	}

	private static List<Item> forms(Thing t) { return t.pieces().keySet().stream().map(id -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id))).filter(i -> Rates.form(i) != null).toList(); }

	private boolean wanted(Thing t) { return account() != null && account().wish().equals(t.id()); }
	private byte[] curve(Thing t) { Rate r = BankClient.RATES.get(t.id()); return r == null ? new byte[0] : r.curve(); }
	/** The price now as a part of the usual one. */
	private double part(Thing t) {
		Rate r = BankClient.RATES.get(t.id());
		return (r == null ? 1 : Curve.part(r.sold(), r.depth())) * (wanted(t) ? 2 : 1);
	}

	private void drawThing(GuiGraphics g, int mouseX, int mouseY) {
		Thing t = thing;
		Rate r = BankClient.RATES.get(t.id());
		double part = part(t);
		int y = top();
		Draw.tray(g, Rates.main(t), cx, y);
		Theme.text(g, Rates.title(t), cx + 46, y + 2, cw - 46, Theme.TEXT);
		Theme.big(g, Teller.text(Draw.micros(t.price() * part)), cx + 46, y + 14, 1.5f, Draw.color(part));
		Theme.text(g, wanted(t) ? "Needed now: double price" : "Usual price " + Teller.text(Draw.micros(t.price())), cx + 46, y + 30, cw - 46, Theme.DIM);
		y += 45;
		List<Item> forms = forms(t);
		// A few forms with their prices, or many as pictures only: discs, sherds and wool.
		boolean many = forms.size() > 8;
		int cell = many ? 18 : cw / Math.max(1, cw / 60), columns = cw / cell, rowsH = forms.size() == 1 ? 0 : (forms.size() + columns - 1) / columns * 18;
		int h = Math.clamp(bottom() - y - 35 - rowsH, 24, 90);
		double most = wanted(t) || curveMost(t) > 1.05 ? 2 : 1;
		g.fill(cx, y, cx + cw, y + h, 0xff120d0a);
		Draw.dots(g, cx, y + 1 + (int) ((h - 3) * (1 - 1 / most)), cw, Theme.LINE);
		Draw.dots(g, cx, y + 1 + (int) ((h - 3) * (1 - .5 / most)), cw, Theme.LINE);
		Draw.history(g, curve(t), cx, y + 1, cw, h - 1, most, Draw.color(part));
		if (mouseX >= cx && mouseX < cx + cw && mouseY >= y && mouseY < y + h) {
			double i = (double) (mouseX - cx) / (cw - 1);
			g.fill(mouseX, y, mouseX + 1, y + h, 0x80f6ead0);
			double ago = (1 - i) * Curve.GONE_DAYS;
			g.setTooltipForNextFrame(font, Component.literal(Teller.text(Draw.micros(t.price() * Draw.at(curve(t), i))) + (ago < .1 ? " now" : String.format(Locale.ROOT, ", %.1f game days ago", ago))), mouseX, mouseY);
		}
		y += h + 2;
		Theme.text(g, "5 game days ago", cx, y, cw / 2, Theme.FAINT);
		Theme.textRight(g, "now", cx + cw, y, cw / 2, Theme.FAINT);
		y += 11;
		String state = r == null || r.sold() < .5 ? (wanted(t) ? "Twice the usual price" : "The full price") + ". After " + String.format(Locale.ROOT, "%,d", Math.round(Math.max(1, t.depth() * BankClient.crowd))) + " sold it is half." : "Players sold " + String.format(Locale.ROOT, "%,d", Math.round(r.sold() / t.mainPieces() + .49)) + " lately. Back to normal in " + Clock.text(r.goneIn()) + ".";
		y += Theme.paragraph(g, state, cx, y, cw, Theme.DIM) + 2;
		if (forms.size() == 1) return;
		for (int i = 0; i < forms.size(); i++) {
			int x = cx + i % columns * cell, fy = y + i / columns * 18;
			if (fy + 16 > bottom()) break;
			Draw.item(g, forms.get(i), x, fy);
			String price = formPrice(t, forms.get(i), part);
			if (!many) Theme.text(g, price, x + 18, fy + 5, cell - 19, Theme.TEXT);
			if (mouseX >= x && mouseX < x + cell && mouseY >= fy && mouseY < fy + 18) g.setTooltipForNextFrame(font, Component.literal(Rates.name(forms.get(i)) + ", " + price), mouseX, mouseY);
		}
	}

	private static String formPrice(Thing t, Item form, double part) { return Teller.text(Draw.micros(t.piecePrice() * Rates.form(form).pieces() * part)); }
	private double curveMost(Thing t) { double m = 1; for (byte b : curve(t)) m = Math.max(m, (b & 255) / 100.0); return m; }

	// ---- loan ----

	/** Low enough that the price of the loan is told in full also on a small window. */
	private static final int LOAN_CARD = 51;

	private void buildLoan() {
		Account a = account();
		if (a.owes() > 0) {
			long can = Math.min(a.owes(), a.balance());
			if (sure && can > 0) {
				mainButton(cx, bottom() - 38, cw, 20, "Yes, pay " + Money.text(can), () -> send(new BankNet.Borrow(0)));
				button(cx, bottom() - 16, cw, 16, "No, wait", () -> { sure = false; refresh(); });
			} else mainButton(cx, bottom() - 38, cw, 20, can <= 0 ? "Nothing to pay with" : can == a.owes() ? "Pay back " + Money.text(can) + " now" : "Pay " + Money.text(can) + " of it now", this::ask).active = can > 0;
			return;
		}
		int y = top() + LOAN_CARD + 4;
		typing = numberField(cx, y, cw, 20, "How many dollars?");
		typing.setValue(amount);
		typing.setResponder(this::typed);
		write = !amount.isEmpty();
		int w = (cw - 6) / 4;
		String[] names = {"A little", "Half", "Most", "All"};
		double[] parts = {.25, .5, .75, 1};
		for (int i = 0; i < 4; i++) {
			long q = Math.max(1, Math.round(a.limit() * parts[i]));
			button(cx + i * (w + 2), y + 23, w, 15, names[i], () -> { amount = "" + q; sure = false; refresh(); });
		}
		if (sure) {
			mainButton(cx, bottom() - 38, cw, 20, "Yes, borrow " + Money.text(number()), () -> send(new BankNet.Borrow(number())));
			button(cx, bottom() - 16, cw, 16, "No, wait", () -> { sure = false; refresh(); });
		} else mainButton(cx, bottom() - 38, cw, 20, "Borrow", () -> {
			if (number() > 0 && number() <= account().limit()) ask(); else say(number() <= 0 ? "Type how much you need" : "You can borrow up to " + Money.text(account().limit()), true);
		});
	}

	private void drawLoan(GuiGraphics g) {
		Account a = account();
		int y = top();
		Theme.card(g, cx, y, cw, a.owes() > 0 ? 60 : LOAN_CARD, false);
		if (a.owes() > 0) {
			Loan loan = new Loan(0, a.borrowed(), a.owes());
			Theme.text(g, "You still owe the bank", cx + 8, y + 7, cw - 16, Theme.DIM);
			Theme.big(g, Money.text(a.owes()), cx + 8, y + 19, 2, Theme.AMBER);
			Theme.bar(g, cx + 8, y + 40, cw - 16, 5, loan.progress(), Theme.BRASS);
			Theme.text(g, Money.text(Loan.back(a.borrowed()) - a.owes()) + " of " + Money.text(Loan.back(a.borrowed())) + " paid back", cx + 8, y + 48, cw - 16, Theme.FAINT);
			Theme.paragraph(g, "Nobody comes to collect. What you earn at a bank counter or in your shops goes to the loan first, until it is paid.", cx + 1, y + 68, cw - 2, Theme.DIM);
			return;
		}
		Theme.text(g, "You can borrow up to", cx + 8, y + 5, cw - 16, Theme.DIM);
		Theme.big(g, Money.text(a.limit()), cx + 8, y + 17, 2, Theme.TEXT);
		Theme.text(g, a.limit() <= Loan.LEAST ? "More when you sell more to the bank" : "Half of what the bank and jobs paid you", cx + 8, y + 38, cw - 16, Theme.FAINT);
		long n = number();
		int ty = top() + LOAN_CARD + 4 + 41, room = bottom() - 40 - ty;
		String text = n > a.limit() ? "That is more than you can borrow now." : n > 0 ? "You pay back " + Money.text(Loan.back(n)) + ", a fifth more. Your next sales pay for it." : "You pay back a fifth more. It comes out of your next sales by itself.";
		if (room >= 20) Theme.paragraph(g, text, cx + 1, ty, cw - 2, n > a.limit() ? Theme.RED : Theme.DIM); else if (room >= 9) Theme.text(g, n > 0 && n <= a.limit() ? "You pay back " + Money.text(Loan.back(n)) : "You pay back a fifth more.", cx + 1, ty, cw, n > a.limit() ? Theme.RED : Theme.DIM);
	}

	// ---- richest ----

	private static final int[] MEDALS = {0xffffd45e, 0xffd3d9de, 0xffd58a4e};

	private void buildRich() {
		List<Person> people = account().people();
		double most = people.isEmpty() ? 1 : Math.max(1, people.getFirst().wealth());
		Rows<Person> r = rows(cx, top(), cw, bottom() - top() - 12, 26, (g, p, x, y, w, h, hot) -> {
			int place = people.indexOf(p);
			boolean me = p.id().equals(minecraft.player.getUUID());
			Theme.chip(g, x + 4, y + 6, 14, 14, place < 3 ? MEDALS[place] : 0xff3a2b1f);
			Theme.textCenter(g, "" + (place + 1), x + 11, y + 9, 14, place < 3 ? 0xff3a2413 : Theme.DIM);
			Draw.face(g, p.id(), x + 23, y + 5, 16);
			int mw = Theme.textRight(g, p.wealth() == 0 ? "under $100" : Money.text(p.wealth()) + "+", x + w - 6, y + 5, 90, Theme.TEXT);
			Theme.text(g, p.name(), x + 45, y + 5, w - 56 - mw, me ? Theme.BRASS_LIGHT : Theme.TEXT);
			Theme.bar(g, x + 45, y + 17, w - 51, 3, p.wealth() / most, place < 3 ? MEDALS[place] : Theme.BRASS_DARK);
		}, null);
		r.empty = "Nobody has an account yet.";
		r.set(people);
		list = r;
	}
}
