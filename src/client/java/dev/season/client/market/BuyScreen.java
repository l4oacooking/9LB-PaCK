package dev.season.client.market;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.market.Deal;
import dev.season.market.Goods;
import dev.season.market.MarketNet;
import dev.season.market.StallEntity;
import dev.season.market.Stalls;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** The menu of somebody else's stall: what it costs, and one click to buy. Follows the stall while it is open. */
final class BuyScreen extends PanelScreen {
	private static final int[] PACKS = { 1, 5 };

	private final BlockPos pos;
	private final Btn[] buy = new Btn[3];

	BuyScreen(BlockPos pos, String owner) { super(owner + "'s stall", 264, 162); this.pos = pos; }

	private StallEntity stall() { return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof StallEntity be ? be : null; }

	@Override protected void build() {
		int w = (cw - 8) / 3, y = cy + ch - 48;
		for (int i = 0; i < 3; i++) {
			int n = i;
			buy[i] = i == 0 ? mainButton(cx, y, w, 20, "", () -> buy(n)) : button(cx + i * (w + 4), y, w, 20, "", () -> buy(n));
		}
		update();
	}

	/** Packs behind a button. */
	private int packs(int button, StallEntity be) { return button < 2 ? PACKS[button] : most(be); }
	private int most(StallEntity be) { return be.deal().most(be.count(), MarketData.balance, Stalls.room(minecraft.player.getInventory(), be.kind())); }

	private void buy(int button) {
		StallEntity be = stall();
		if (be != null) ClientNet.send(new MarketNet.Buy(pos, be.revision(), packs(button, be)));
	}

	@Override public void tick() {
		super.tick();
		if (stall() == null || !minecraft.player.isAlive() || !minecraft.player.isWithinBlockInteractionRange(pos, 4)) { onClose(); return; }
		update();
	}

	private void update() {
		StallEntity be = stall();
		if (be == null) return;
		int most = be.missing().isPresent() || be.kind().isEmpty() ? 0 : most(be);
		boolean single = be.deal().amount() == 1;
		buy[0].label(single ? "Buy 1" : "1 pack");
		buy[1].label(single ? "Buy 5" : "5 packs");
		buy[2].label(most > 0 ? "All " + most : "All");
		buy[0].active = most >= 1;
		buy[1].active = most >= 5;
		buy[2].active = most >= 1;
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		StallEntity be = stall();
		if (be == null) return;
		if (be.owner() != null) MarketData.face(g, be.owner(), px + pw - 24, py + 8, 12);
		ItemStack kind = be.kind();
		Deal deal = be.deal();
		int packs = deal.packs(be.count());
		boolean open = packs > 0 && be.missing().isEmpty();
		// The goods on a walnut board.
		Theme.chip(g, cx, cy + 2, 60, 60, 0xff0d0906);
		Theme.chip(g, cx + 1, cy + 3, 58, 58, Theme.CARD);
		g.fill(cx + 1, cy + 52, cx + 59, cy + 54, Theme.WALNUT_LIGHT);
		g.fill(cx + 1, cy + 54, cx + 59, cy + 60, Theme.WALNUT);
		g.fill(cx + 1, cy + 60, cx + 59, cy + 61, Theme.WALNUT_DARK);
		if (!kind.isEmpty()) MarketData.item(g, kind, cx + 6, cy + 5, 3);
		int x = cx + 70, w = cw - 70;
		if (kind.isEmpty()) { Theme.paragraph(g, "There is nothing in this stall yet. Come back later.", x, cy + 8, w, Theme.DIM); return; }
		Theme.text(g, Goods.name(kind), x, cy + 4, w, Theme.TEXT);
		if (deal.set()) {
			Theme.big(g, Money.text(deal.price()), x, cy + 17, 2, open ? Theme.BRASS_LIGHT : Theme.FAINT);
			Theme.text(g, deal.amount() == 1 ? "for one piece" : "for a pack of " + deal.amount() + " (" + MarketData.cents(deal.each()) + " each)", x, cy + 37, w, Theme.DIM);
		}
		String s = be.missing().isPresent() ? "Closed: no licence for this" : !deal.set() ? "No price yet" : packs == 0 ? "Sold out" : MarketData.left(deal, packs);
		Theme.text(g, s, x, cy + 50, w, open ? Theme.GREEN : Theme.AMBER);

		int y = cy + ch - 11, bw = (cw - 8) / 3;
		g.fill(cx, cy + ch - 54, cx + cw, cy + ch - 53, Theme.LINE);
		Theme.text(g, "You have " + Money.text(MarketData.balance), cx, y, cw / 2, open && MarketData.balance < deal.price() ? Theme.RED : Theme.DIM);
		if (open && Stalls.room(minecraft.player.getInventory(), kind) < deal.amount()) Theme.textRight(g, "Your pockets are full", cx + cw, y, cw / 2 - 4, Theme.AMBER);
		if (open) for (int i = 0; i < 3; i++) {
			int n = packs(i, be);
			if (n < 1 || n > packs) continue;
			long total = deal.price() * n;
			Theme.textCenter(g, Money.text(total), cx + i * (bw + 4) + bw / 2, cy + ch - 25, bw, total <= MarketData.balance ? Theme.GREEN : Theme.RED);
		}
	}

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		StallEntity be = stall();
		if (be != null && !be.kind().isEmpty() && mouseX >= cx && mouseX < cx + 60 && mouseY >= cy + 2 && mouseY < cy + 62) g.setTooltipForNextFrame(font, be.kind(), mouseX, mouseY);
	}
}
