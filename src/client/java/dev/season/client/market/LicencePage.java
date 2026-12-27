package dev.season.client.market;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Theme;
import dev.season.market.Group;
import dev.season.market.Licences;
import dev.season.market.MarketNet.Act;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** One licence: what belongs to it, who has it, and what one can do about it. */
final class LicencePage extends MarketPage {
	private final Group group;
	private final boolean stall;
	private final List<ItemStack> examples;
	private Field bid;
	private Btn send;
	private String typed = "";
	/** The smallest bid the field was filled for; when it goes up, the number follows unless somebody has typed their own. */
	private long filled = -1;

	LicencePage(Group group) { this(group, false); }

	/** @param stall opened by a shop item whose owner has no licence for the goods; the page says so */
	LicencePage(Group group, boolean stall) {
		super(group.title);
		this.group = group;
		this.stall = stall;
		examples = group.examples.stream().map(MarketData::item).toList();
	}

	@Override protected void back() { minecraft.setScreen(MarketApp.licences()); }

	private Licences licences() { return MarketData.state.licences(); }
	private String name(UUID who) { return who.equals(MarketData.me()) ? "you" : MarketData.state.name(who); }

	/** Where the buttons begin: they are at the bottom, one below the other. */
	private int buttons(int n) { return cy + ch - n * 21 + 3; }

	@Override protected void build() {
		bid = null;
		if (MarketData.state == null) return;
		Licences l = licences();
		UUID me = MarketData.me();
		Licences.Licence own = l.owned().get(group);
		Licences.Auction a = l.auctions().get(group);
		Licences.Offer o = l.offers().get(group);
		if (a != null) {
			if (a.leader().equals(me)) return;
			long least = l.leastBid(me, group);
			if (typed.isEmpty() || typed.equals("" + filled)) typed = "" + least;
			filled = least;
			int y = buttons(1);
			bid = numberField(cx, y, cw / 2 - 2, 18, "Your bid in $");
			bid.setValue(typed);
			bid.setResponder(s -> typed = s);
			send = mainButton(cx + cw / 2 + 2, y, cw - cw / 2 - 2, 18, "Bid", () -> bid.number().ifPresent(n -> MarketData.send(Act.BID, group, n, null)));
		} else if (own == null) {
			long price = l.price(me);
			if (l.firstIsFree(me)) sure(buttons(1), "Take it, it is free", "Yes, this one", false, () -> MarketData.send(Act.TAKE, group, 0, null));
			else sure(buttons(1), "Start the bidding with " + Money.text(price), "Put " + Money.text(price) + " aside?", false, () -> MarketData.send(Act.TAKE, group, price, null));
		} else if (own.owner().equals(me)) {
			int y = buttons(3);
			if (o != null) { button(cx, y, cw, 18, "Take back the offer", () -> MarketData.send(Act.DROP_OFFER, group, 0, null)); y += 21; }
			else { mainButton(cx, y, cw, 18, "Sell it to a friend", () -> minecraft.setScreen(new FriendPage(group, false))); y += 21; }
			if (own.lent().isPresent()) button(cx, y, cw, 18, "Take it back from " + name(own.lent().get()), () -> MarketData.send(Act.END_LENDING, group, 0, null));
			else button(cx, y, cw, 18, "Lend it to a friend", () -> minecraft.setScreen(new FriendPage(group, true)));
			y += 21;
			sure(y, "Give it up", "Really? No money back", true, () -> MarketData.send(Act.GIVE_UP, group, 0, null));
		} else if (o != null && o.to().equals(me)) {
			sure(buttons(2), o.price() == 0 ? "Take the present" : "Buy it for " + Money.text(o.price()), "Yes, I want it", false, () -> MarketData.send(Act.ACCEPT, group, o.price(), null));
			button(cx, buttons(1), cw, 18, "No, thanks", () -> MarketData.send(Act.DROP_OFFER, group, 0, null));
		} else if (l.mayUse(me, group)) button(cx, buttons(1), cw, 18, "Give it back", () -> MarketData.send(Act.END_LENDING, group, 0, null));
	}

	@Override protected void changed() {
		boolean typing = bid != null && bid.isFocused();
		refresh();
		if (typing && bid != null) setFocused(bid);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (waiting(g)) return;
		Licences l = licences();
		UUID me = MarketData.me();
		Licences.Licence own = l.owned().get(group);
		Licences.Auction a = l.auctions().get(group);
		Licences.Offer o = l.offers().get(group);
		if (send != null && bid != null) send.active = bid.number().isPresent() && bid.number().getAsLong() >= l.leastBid(me, group);
		// What belongs to it, on a little shelf.
		int n = Math.min(examples.size(), cw / 22), x0 = cx + (cw - n * 22) / 2 + 3;
		for (int i = 0; i < n; i++) g.renderItem(examples.get(i), x0 + i * 22, cy + 1);
		g.fill(cx + 4, cy + 18, cx + cw - 4, cy + 20, Theme.WALNUT_LIGHT);
		g.fill(cx + 4, cy + 20, cx + cw - 4, cy + 21, Theme.WALNUT_DARK);
		int y = cy + 26 + (stall && !l.mayUse(me, group) ? Theme.paragraph(g, "You need this licence to sell that. Until then nobody can buy it.", cx + 2, cy + 26, cw - 4, Theme.AMBER) : Theme.paragraph(g, group.about, cx + 2, cy + 26, cw - 4, Theme.DIM)) + 4;

		if (a != null) {
			long left = a.ends() - MarketData.now();
			boolean lead = a.leader().equals(me);
			Theme.card(g, cx, y, cw, 50, false);
			MarketData.face(g, a.leader(), cx + 6, y + 6, 16);
			Theme.text(g, lead ? "You have the highest bid" : MarketData.state.name(a.leader()) + " leads", cx + 28, y + 5, cw - 34, Theme.TEXT);
			Theme.text(g, Money.text(a.bid()), cx + 28, y + 16, cw - 34, lead ? Theme.GREEN : Theme.AMBER);
			Theme.textRight(g, MarketData.clock(left), cx + cw - 6, y + 16, 40, left < 600 ? Theme.RED : Theme.TEXT);
			Theme.bar(g, cx + 6, y + 30, cw - 12, 4, (double) left / Licences.BIDDING, left < 600 ? Theme.RED : Theme.BRASS);
			Theme.text(g, lead ? "Your money is put aside." : "You have " + Money.text(MarketData.state.balance()) + ".", cx + 6, y + 38, cw - 12, Theme.DIM);
			y += 54;
			String rule = lead ? "If nobody bids more, it is yours when the time is up." : "Bid at least " + Money.text(l.leastBid(me, group)) + ". If somebody bids more, your money comes back.";
			text(g, rule, y, 1);
		} else if (own == null) {
			Theme.card(g, cx, y, cw, 20, false);
			Theme.text(g, "Nobody has it.", cx + 6, y + 6, cw / 2, Theme.BLUE);
			Theme.textRight(g, l.firstIsFree(me) ? "Free" : Money.text(l.price(me)), cx + cw - 6, y + 6, cw / 2, Theme.BRASS_LIGHT);
			text(g, l.firstIsFree(me) ? "Everybody gets one licence for free, at once. Every further one costs money." : "Friends can bid against you for 5 minutes. If nobody does, it costs this price. You have " + Money.text(MarketData.state.balance()) + ". Each one you take makes the next cost more, also if you give it away.", y + 24, 1);
		} else {
			boolean mine = own.owner().equals(me);
			int h = mine ? 40 : 28;
			Theme.card(g, cx, y, cw, h, false);
			MarketData.face(g, own.owner(), cx + 6, y + 6, 16);
			Theme.text(g, mine ? "It is yours" : MarketData.state.name(own.owner()) + " has it", cx + 28, y + 5, cw - 34, mine ? Theme.GREEN : Theme.TEXT);
			Theme.text(g, mine && o != null ? "offered to " + name(o.to()) + (o.price() == 0 ? "" : " for " + Money.text(o.price())) : own.lent().map(f -> "lent to " + name(f)).orElse(mine ? "only you may sell this" : "only they may sell this"), cx + 28, y + 16, cw - 34, Theme.DIM);
			if (mine) {
				long idle = l.idle(group);
				Theme.bar(g, cx + 6, y + 31, 50, 4, (double) idle / Licences.IDLE, idle >= Licences.IDLE - Licences.WARNING ? Theme.RED : Theme.BRASS);
				Theme.text(g, idle / Clock.DAY + " of 15 days unused", cx + 62, y + 29, cw - 68, Theme.DIM);
				text(g, "Sell something or refill your shop now and then: after 15 game days without that it goes back.", y + h + 4, 3);
			} else if (o != null && o.to().equals(me)) text(g, o.price() == 0 ? MarketData.state.name(own.owner()) + " wants to give it to you for nothing." : "They want " + Money.text(o.price()) + " for it. You have " + Money.text(MarketData.state.balance()) + ".", y + h + 4, 2);
			else text(g, l.mayUse(me, group) ? "You may sell these goods until " + MarketData.state.name(own.owner()) + " takes it back." : "Ask them to sell or lend it to you. Handing things over by hand is always allowed.", y + h + 4, 1);
		}
	}

	/** Small print, left out where a small window has no room for it above the buttons. */
	private void text(GuiGraphics g, String s, int y, int rows) { if (y + font.split(net.minecraft.network.chat.FormattedText.of(s), cw - 4).size() * 10 <= buttons(rows)) Theme.paragraph(g, s, cx + 2, y, cw - 4, Theme.FAINT); }

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		super.over(g, mouseX, mouseY);
		int n = Math.min(examples.size(), cw / 22), x0 = cx + (cw - n * 22) / 2 + 3, i = (mouseX - x0) / 22;
		if (mouseY >= cy + 1 && mouseY < cy + 17 && mouseX >= x0 && i < n && (mouseX - x0) % 22 < 16) g.setTooltipForNextFrame(font, examples.get(i).getHoverName(), mouseX, mouseY);
	}
}
