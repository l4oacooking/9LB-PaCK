package dev.season.client.market;

import dev.season.api.Money;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.market.Goods;
import dev.season.market.Group;
import dev.season.market.Licences;
import dev.season.market.MarketNet;
import dev.season.market.Stalls;
import dev.season.market.Where;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;

/** The app "Market": everything that is for sale in the world, one's own stalls, and the licences. */
final class MarketApp extends MarketPage {
	private enum Sort { NEAR("Near"), CHEAP("Cheap"), NAME("A to Z"); final String label; Sort(String l) { label = l; } }

	// Remembered until the game is closed, so going back from a page leads to where one was.
	private static int tab;
	private static String search = "";
	private static Sort sort = Sort.NEAR;
	private static final double[] SCROLL = new double[3];

	private Rows<Stalls.Entry> stalls;
	private Rows<Group> papers;

	MarketApp() { super("Market"); }

	/** Opens the licences at once. */
	static MarketApp licences() { tab = 2; return new MarketApp(); }

	@Override protected void build() {
		stalls = null;
		papers = null;
		int top = cy + tabs(tab, i -> { keep(); tab = i; refresh(); }, "Goods", "My stalls", "Licences"), bottom = cy + ch;
		if (tab == 0) {
			Field f = field(cx, top, cw - 52, 16, "Search goods or friends", 40);
			f.setValue(search);
			f.setResponder(s -> { search = s; fill(); });
			button(cx + cw - 50, top, 50, 16, sort.label, () -> { sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length]; SCROLL[0] = 0; refresh(); });
			stalls = rows(cx, top + 20, cw, bottom - top - 20, 28, this::goods, e -> open(new StallPage(e.at())));
		} else if (tab == 1) stalls = rows(cx, top, cw, bottom - top, 28, this::own, e -> open(new StallPage(e.at())));
		else papers = rows(cx, top + 13, cw, bottom - top - 13, 26, this::paper, g -> open(new LicencePage(g)));
		fill();
		if (stalls != null) stalls.scroll(SCROLL[tab]);
		if (papers != null) papers.scroll(SCROLL[tab]);
	}

	private void open(MarketPage page) { keep(); minecraft.setScreen(page); }
	private void keep() { if (stalls != null) SCROLL[tab] = stalls.scroll(); if (papers != null) SCROLL[tab] = papers.scroll(); }

	/** Only the lists get new things, so what is typed and the place in the list stay. */
	@Override protected void changed() { fill(); }

	private void fill() {
		MarketNet.State s = MarketData.state;
		if (s == null) return;
		UUID me = MarketData.me();
		if (papers != null) { papers.set(java.util.Arrays.stream(Group.values()).sorted(Comparator.comparingInt(g -> rank(s.licences(), g, me))).toList()); return; }
		List<Stalls.Entry> list = new ArrayList<>(s.stalls());
		if (tab == 1) {
			list.removeIf(e -> !e.owner().equals(me));
			list.sort(Comparator.comparingDouble(MarketApp::far));
			stalls.empty = "You have no stall yet. Craft one from wool, sticks, a torch, planks and a chest, put it where friends pass by and right-click it to fill it.";
		} else {
			String q = search.strip().toLowerCase(Locale.ROOT);
			list.removeIf(e -> e.kind().isEmpty() || !e.deal().set() || closed(e) || !(Goods.name(e.kind()) + " " + s.name(e.owner())).toLowerCase(Locale.ROOT).contains(q));
			Comparator<Stalls.Entry> by = switch (sort) {
				case NEAR -> Comparator.comparingDouble(MarketApp::far);
				case CHEAP -> Comparator.comparingDouble(e -> e.deal().each());
				case NAME -> Comparator.comparing(e -> Goods.name(e.kind()), String.CASE_INSENSITIVE_ORDER);
			};
			// What is sold out comes last, whatever the order.
			list.sort(Comparator.<Stalls.Entry>comparingInt(e -> e.deal().packs(e.count()) > 0 ? 0 : 1).thenComparing(by));
			stalls.empty = q.isEmpty() ? "Nobody sells anything yet. Build a market stall and be the first." : "Nobody sells \"" + search.strip() + "\" right now.";
		}
		stalls.set(list);
	}

	/** Biddings first, because they end soon; then what concerns me; then what one can get. */
	private static int rank(Licences l, Group g, UUID me) {
		int by = l.auctions().containsKey(g) ? 0 : l.offers().containsKey(g) && l.offers().get(g).to().equals(me) ? 1 : l.mayUse(me, g) ? 2 : !l.owned().containsKey(g) ? 3 : 4;
		return by * 100 + g.ordinal();
	}

	// ---- where ----

	static boolean closed(Stalls.Entry e) { return missing(e).isPresent(); }
	/** The licence the owner of this stall lacks. */
	static Optional<Group> missing(Stalls.Entry e) { return e.needs().stream().filter(g -> !MarketData.state.licences().mayUse(e.owner(), g)).findFirst(); }

	private static double far(Stalls.Entry e) {
		var p = net.minecraft.client.Minecraft.getInstance().player;
		return e.at().dimension() != p.level().dimension() ? 1e9 : Math.hypot(e.at().pos().getX() + .5 - p.getX(), e.at().pos().getZ() + .5 - p.getZ());
	}

	static String where(GlobalPos at) { return where(at, false); }
	private static String where(GlobalPos at, boolean brief) {
		var p = net.minecraft.client.Minecraft.getInstance().player;
		if (at.dimension() == p.level().dimension()) {
			double dx = at.pos().getX() + .5 - p.getX(), dz = at.pos().getZ() + .5 - p.getZ();
			return brief ? Where.far(dx, dz) : Where.text(dx, dz);
		}
		return at.dimension() == Level.NETHER ? "in the Nether" : at.dimension() == Level.END ? "in the End" : at.dimension() == Level.OVERWORLD ? "in the Overworld" : "in another world";
	}

	// ---- rows ----

	private void goods(GuiGraphics g, Stalls.Entry e, int x, int y, int w, int h, boolean hot) {
		int packs = e.deal().packs(e.count());
		thing(g, e, x, y, w, packs > 0 ? Money.text(e.price()) : "Sold out", packs > 0 ? Theme.GREEN : Theme.FAINT);
		String left = packs == 0 ? "" : e.amount() == 1 ? packs + " left" : packs + (packs == 1 ? " pack" : " packs");
		int r = Theme.textRight(g, left, x + w - 5, y + 16, 60, Theme.FAINT);
		// The way first: a long name may be cut, the distance may not.
		Theme.text(g, where(e.at(), true) + ", " + MarketData.state.name(e.owner()), x + 26, y + 16, w - 34 - r, Theme.DIM);
	}

	private void own(GuiGraphics g, Stalls.Entry e, int x, int y, int w, int h, boolean hot) {
		int packs = e.deal().packs(e.count());
		thing(g, e, x, y, w, e.deal().set() ? Money.text(e.price()) : "", Theme.TEXT);
		Optional<Group> missing = missing(e);
		String s = e.kind().isEmpty() ? "Empty" : missing.isPresent() ? "Closed, no licence" : !e.deal().set() ? "No price yet" : packs == 0 ? "Sold out" : MarketData.left(e.deal(), packs);
		int sw = Theme.text(g, s, x + 26, y + 16, w - 32, missing.isPresent() || !e.deal().set() || packs == 0 ? Theme.AMBER : Theme.GREEN);
		Theme.textRight(g, where(e.at(), true), x + w - 5, y + 16, w - 40 - sw, Theme.FAINT);
	}

	private static void thing(GuiGraphics g, Stalls.Entry e, int x, int y, int w, String right, int color) {
		MarketData.slot(g, x + 5, y + 6);
		if (!e.kind().isEmpty()) g.renderItem(e.kind(), x + 5, y + 6);
		int r = Theme.textRight(g, right, x + w - 5, y + 5, 80, color);
		Theme.text(g, e.kind().isEmpty() ? "Empty stall" : Goods.name(e.kind(), e.deal().set() ? e.amount() : 1), x + 26, y + 5, w - 36 - r, Theme.TEXT);
	}

	private void paper(GuiGraphics g, Group group, int x, int y, int w, int h, boolean hot) {
		Licences l = MarketData.state.licences();
		UUID me = MarketData.me();
		Licences.Licence own = l.owned().get(group);
		Licences.Auction a = l.auctions().get(group);
		Licences.Offer o = l.offers().get(group);
		MarketData.slot(g, x + 5, y + 5);
		g.renderItem(MarketData.item(group.icon), x + 5, y + 5);
		Theme.text(g, group.title, x + 26, y + 4, w - 32, Theme.TEXT);
		String s;
		int c;
		if (a != null) {
			boolean lead = a.leader().equals(me);
			s = (lead ? "You lead with " : "Bidding: ") + Money.text(a.bid());
			c = lead ? Theme.GREEN : Theme.AMBER;
			Theme.textRight(g, MarketData.clock(a.ends() - MarketData.now()), x + w - 5, y + 15, 40, c);
		} else if (own == null) { s = l.firstIsFree(me) ? "Free for you" : "Nobody has it"; c = Theme.BLUE; }
		else if (o != null && o.to().equals(me)) { s = "Offered by " + MarketData.state.name(own.owner()); c = Theme.AMBER; }
		else if (own.owner().equals(me)) {
			boolean late = own.warned();
			s = late ? "Yours, but unused for long" : o != null ? "Yours, offered to " + MarketData.state.name(o.to()) : own.lent().map(f -> "Yours, lent to " + MarketData.state.name(f)).orElse("Yours");
			c = late ? Theme.AMBER : Theme.GREEN;
		} else if (l.mayUse(me, group)) { s = "Lent to you by " + MarketData.state.name(own.owner()); c = Theme.GREEN; }
		else { s = MarketData.state.name(own.owner()) + " has it"; c = Theme.DIM; }
		Theme.text(g, s, x + 26, y + 15, w - 32 - (a != null ? 34 : 0), c);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (waiting(g) || tab != 2) return;
		Licences l = MarketData.state.licences();
		UUID me = MarketData.me();
		Theme.text(g, l.firstIsFree(me) ? "Your first licence is free!" : "Your next licence costs " + Money.text(l.price(me)) + ".", cx + 2, cy + 20, cw - 4, l.firstIsFree(me) ? Theme.AMBER : Theme.DIM);
	}
}
