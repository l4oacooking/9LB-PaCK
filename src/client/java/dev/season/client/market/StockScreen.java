package dev.season.client.market;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Theme;
import dev.season.market.Deal;
import dev.season.market.Goods;
import dev.season.market.Group;
import dev.season.market.MarketNet;
import dev.season.market.StallEntity;
import dev.season.market.StallMenu;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The owner's menu: the goods in 27 slots, the size of a pack and its price. */
final class StockScreen extends AbstractContainerScreen<StallMenu> {
	private static final int W = 212, H = 232;

	private Field amount, price;
	private Btn save, licence;
	private String typedAmount = "", typedPrice = "";
	/** The state of the stall the two numbers were filled in for. */
	private int shown;
	private boolean filled;
	private String message = "";
	private boolean bad;
	private long until;

	StockScreen(StallMenu menu, Inventory bag) {
		super(menu, bag, Component.literal(net.minecraft.client.Minecraft.getInstance().level.getBlockEntity(menu.pos) instanceof StallEntity be && !be.display() ? "My stall" : "My shop item"));
		imageWidth = W;
		imageHeight = H;
	}

	private StallEntity stall() { return minecraft.level != null && minecraft.level.getBlockEntity(menu.pos) instanceof StallEntity be ? be : null; }

	void say(String text, boolean bad) { message = text; this.bad = bad; until = Util.getMillis() + 5000; }

	@Override protected void init() {
		super.init();
		int x = leftPos + 12, y = topPos + 46;
		amount = addRenderableWidget(Field.number(x + 42, y, 30, 16, "1"));
		amount.setMaxLength(4);
		price = addRenderableWidget(Field.number(x + 104, y, 44, 16, "price"));
		price.setMaxLength(10);
		amount.setValue(typedAmount);
		price.setValue(typedPrice);
		amount.setResponder(s -> typedAmount = s);
		price.setResponder(s -> typedPrice = s);
		save = addRenderableWidget(new Btn(x + 152, y, 36, 16, "Save", Btn.Kind.MAIN, this::save));
		licence = addRenderableWidget(new Btn(x + 142, y + 19, 46, 15, "Get it", Btn.Kind.MAIN, this::openLicence));
		update();
	}

	private void openLicence() {
		StallEntity be = stall();
		if (be == null) return;
		be.missing().ifPresent(g -> {
			MarketData.TOLD.add(g);
			sendPrice();
			minecraft.player.closeContainer();
			minecraft.setScreen(new LicencePage(g, true));
		});
	}

	/** What is typed, if it is a price that can be saved and not the one the stall already has. */
	private Optional<Deal> typed() {
		StallEntity be = stall();
		OptionalLong a = amount.getValue().isEmpty() ? OptionalLong.of(1) : amount.number(), p = price.number();
		if (be == null || be.kind().isEmpty() || a.isEmpty() || p.isEmpty() || Deal.problem(a.getAsLong(), p.getAsLong(), StallEntity.SLOTS, be.kind().getMaxStackSize()) != null) return Optional.empty();
		Deal d = new Deal((int) a.getAsLong(), p.getAsLong());
		return d.equals(be.deal()) ? Optional.empty() : Optional.of(d);
	}

	private void sendPrice() { typed().ifPresent(d -> ClientNet.send(new MarketNet.Price(d.amount(), d.price()))); }

	private void save() {
		StallEntity be = stall();
		if (be == null) return;
		if (be.kind().isEmpty()) { say("Put something in first.", true); return; }
		OptionalLong a = amount.getValue().isEmpty() ? OptionalLong.of(1) : amount.number();
		String problem = price.number().isEmpty() || a.isEmpty() ? "Type a price." : Deal.problem(a.getAsLong(), price.number().getAsLong(), StallEntity.SLOTS, be.kind().getMaxStackSize());
		if (problem != null) say(problem, true); else sendPrice();
	}

	@Override protected void containerTick() {
		super.containerTick();
		if (stall() == null) { onClose(); return; }
		update();
	}

	private void update() {
		StallEntity be = stall();
		if (be == null) return;
		if (!filled || shown != be.revision()) {
			// Another kind of goods or a new price. What somebody is typing at this moment stays.
			boolean typing = filled && be.deal().set() && (amount.isFocused() || price.isFocused());
			filled = true;
			shown = be.revision();
			if (!typing) {
				amount.setValue("" + (be.deal().set() ? be.deal().amount() : be.kind().isEmpty() ? 1 : Math.min(16, be.kind().getMaxStackSize())));
				price.setValue(be.deal().set() ? "" + be.deal().price() : "");
			}
		}
		licence.visible = be.missing().isPresent();
		save.active = typed().isPresent();
	}

	@Override public void onClose() {
		// The first time without a licence for the goods, the app opens where one gets it. Later the button is enough.
		StallEntity be = stall();
		if (be != null && be.count() > 0 && be.missing().filter(g -> !MarketData.TOLD.contains(g)).isPresent()) { openLicence(); return; }
		// A number that was typed is meant, also without a click on "Save".
		sendPrice();
		super.onClose();
	}

	/** A click beside the numbers ends typing, so the keys work as in every other chest again. */
	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (!amount.isMouseOver(e.x(), e.y()) && !price.isMouseOver(e.x(), e.y())) setFocused(null);
		return super.mouseClicked(e, twice);
	}

	@Override public boolean keyPressed(KeyEvent e) {
		if (e.isEscape()) { onClose(); return true; }
		if (amount.isFocused() || price.isFocused()) {
			if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) { save(); return true; }
			if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_TAB) { setFocused(amount.isFocused() ? price : amount); return true; }
			// The inventory key and the number keys belong to the field while somebody types.
			(amount.isFocused() ? amount : price).keyPressed(e);
			return true;
		}
		return super.keyPressed(e);
	}

	@Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
		int x = leftPos, y = topPos;
		Theme.body(g, x, y, W, H, 6);
		Theme.text(g, getTitle().getString(), x + 12, y + 12, 120, Theme.BRASS_LIGHT);
		g.fill(x + 12, y + 22, x + W - 12, y + 23, Theme.LINE);
		for (Slot s : menu.slots) MarketData.slot(g, x + s.x, y + s.y);
		StallEntity be = stall();
		if (be == null) return;
		ItemStack kind = be.kind();
		int left = x + 12, w = W - 24;
		if (kind.isEmpty()) Theme.text(g, "Put one kind of thing in.", left, y + 30, w, Theme.AMBER);
		else {
			g.renderItem(kind, left, y + 26);
			int r = Theme.textRight(g, be.count() + (be.count() == 1 ? " piece" : " pieces"), left + w, y + 30, 70, Theme.DIM);
			Theme.text(g, Goods.name(kind), left + 21, y + 30, w - 27 - r, Theme.TEXT);
		}
		Theme.text(g, "Pack of", left, y + 50, 40, Theme.DIM);
		Theme.text(g, "for $", left + 75, y + 50, 30, Theme.DIM);
		Theme.text(g, status(be), left, y + 66, w - (be.missing().isPresent() ? 50 : 0), color(be));
		Theme.text(g, hint(be), left, y + 76, w - (be.missing().isPresent() ? 50 : 0), be.missing().isPresent() ? Theme.TEXT : Theme.FAINT);
	}

	private String status(StallEntity be) {
		int packs = be.deal().packs(be.count());
		if (be.kind().isEmpty()) return "It also sells while you are away.";
		if (be.missing().isPresent()) return "You need this licence:";
		if (!be.deal().set()) return "Now type a price for a pack.";
		if (packs == 0) return be.count() == 0 ? "Sold out. Fill it up again." : "Not enough left for a pack.";
		return packs + (packs == 1 ? " pack" : " packs") + " on sale, " + Money.text(be.deal().price() * packs) + " in all.";
	}
	private int color(StallEntity be) { return be.kind().isEmpty() ? Theme.DIM : be.missing().isPresent() || be.deal().packs(be.count()) == 0 ? Theme.AMBER : Theme.GREEN; }

	private String hint(StallEntity be) {
		if (be.missing().isPresent()) return be.missing().get().title;
		MarketNet.Compare c = MarketData.compare;
		if (be.kind().isEmpty() || c.kind().isEmpty() || !c.kind().is(be.kind().getItem())) return "";
		String bank = MarketData.cents(c.bank()), other = MarketData.cents(c.other());
		return c.bank() > 0 && c.other() > 0 ? "A piece: bank " + bank + ", others " + other : c.bank() > 0 ? "The bank pays " + bank + " a piece." : c.other() > 0 ? "Others ask " + other + " a piece." : "The bank does not buy this.";
	}

	@Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

	@Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		if (Util.getMillis() < until) {
			int w = Math.min(W - 24, font.width(message) + 12), x = leftPos + W / 2;
			g.nextStratum();
			Theme.chip(g, x - w / 2, topPos + 8, w, 15, bad ? 0xff5c2219 : 0xff2f4a22);
			Theme.textCenter(g, message, x, topPos + 12, w - 6, Theme.TEXT);
		}
		renderTooltip(g, mouseX, mouseY);
	}

	@Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
		List<Component> lines = new java.util.ArrayList<>(super.getTooltipFromContainerItem(stack));
		// Says before it is put in whether a licence is needed.
		if (hoveredSlot != null && hoveredSlot.index >= StallEntity.SLOTS) {
			List<Group> groups = Goods.groups(stack);
			if (!groups.isEmpty()) lines.add(Component.literal("Licence: " + String.join(", ", groups.stream().map(x -> x.title).toList())).withColor(Theme.BRASS & 0xffffff));
		}
		return lines;
	}
}
