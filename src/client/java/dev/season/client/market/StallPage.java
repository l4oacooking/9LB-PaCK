package dev.season.client.market;

import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.market.Goods;
import dev.season.market.Group;
import dev.season.market.Stalls;
import dev.season.market.Where;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/** One thing for sale: what it costs, and a compass that leads there. */
final class StallPage extends MarketPage {
	private final GlobalPos at;

	StallPage(GlobalPos at) { super("For sale"); this.at = at; }

	@Override protected void back() { minecraft.setScreen(new MarketApp()); }

	private Stalls.Entry entry() { return MarketData.state.stalls().stream().filter(e -> e.at().equals(at)).findFirst().orElse(null); }

	@Override protected void build() {
		Stalls.Entry e = MarketData.state == null ? null : entry();
		// One's own closed stall: what is missing, and the way to it.
		if (e != null && e.owner().equals(MarketData.me())) MarketApp.missing(e).ifPresent(g -> mainButton(cx, cy + ch - 18, cw, 18, "Get \"" + g.title + "\"", () -> minecraft.setScreen(new LicencePage(g, true))));
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (waiting(g)) return;
		Stalls.Entry e = entry();
		if (e == null) { Theme.paragraph(g, "This is not there any more.", cx + 4, cy + 20, cw - 8, Theme.DIM); return; }
		ItemStack kind = e.kind();
		Theme.card(g, cx, cy, cw, 72, false);
		Theme.chip(g, cx + 6, cy + 10, 52, 52, 0xff0d0906);
		if (!kind.isEmpty()) MarketData.item(g, kind, cx + 8, cy + 12, 3);
		int x = cx + 66, w = cw - 72, y = cy + 8;
		Theme.text(g, kind.isEmpty() ? "Empty" : Goods.name(kind, e.deal().set() ? e.amount() : 1), x, y, w, Theme.TEXT);
		if (e.deal().set()) {
			Theme.big(g, Money.text(e.price()), x, y + 13, 1.5f, Theme.BRASS_LIGHT);
			if (e.amount() > 1) Theme.text(g, MarketData.cents(e.deal().each()) + " for one piece", x, y + 30, w, Theme.DIM);
		}
		Optional<Group> missing = MarketApp.missing(e);
		int packs = e.deal().packs(e.count());
		boolean ok = missing.isEmpty() && packs > 0;
		String s = kind.isEmpty() ? "Nothing in it" : missing.isPresent() ? "Closed, no licence" : !e.deal().set() ? "No price yet" : packs == 0 ? "Sold out" : MarketData.left(e.deal(), packs);
		Theme.text(g, s, x, y + 46, w, ok ? Theme.GREEN : Theme.AMBER);

		int top = cy + 76;
		Theme.card(g, cx, top, cw, 24, false);
		MarketData.face(g, e.owner(), cx + 6, top + 5, 14);
		Theme.text(g, e.owner().equals(MarketData.me()) ? "You sell this" : "Sold by " + MarketData.state.name(e.owner()), cx + 26, top + 8, cw - 32, Theme.TEXT);

		top += 28;
		Theme.card(g, cx, top, cw, Math.min(64, cy + ch - top), false);
		var p = minecraft.player;
		boolean here = at.dimension() == p.level().dimension();
		double dx = at.pos().getX() + .5 - p.getX(), dz = at.pos().getZ() + .5 - p.getZ();
		// Without a way there, in another dimension, the needle turns as in the game's own compass.
		MarketData.compass(g, cx + 6, top + 8, here ? Where.yaw(dx, dz) - p.getViewYRot(partial) : net.minecraft.util.Util.getMillis() / 6 % 360);
		x = cx + 58;
		w = cw - 62;
		Theme.text(g, MarketApp.where(at), x, top + 10, w, Theme.TEXT);
		Theme.text(g, "x " + at.pos().getX() + " y " + at.pos().getY() + " z " + at.pos().getZ(), x, top + 23, w, Theme.DIM);
		if (here) Theme.paragraph(g, "The needle shows the way while you walk.", x, top + 37, w, Theme.FAINT);
	}

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		super.over(g, mouseX, mouseY);
		if (MarketData.state == null || entry() == null || entry().kind().isEmpty()) return;
		if (mouseX >= cx + 6 && mouseX < cx + 58 && mouseY >= cy + 10 && mouseY < cy + 62) g.setTooltipForNextFrame(font, entry().kind(), mouseX, mouseY);
	}
}
