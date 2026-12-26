package dev.season.client.museum;

import dev.season.client.ui.Btn;
import dev.season.client.ui.Theme;
import dev.season.museum.TreasureEntity;
import dev.season.museum.TreasureMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The open treasure chest: 27 slots to fill, and the button that shuts it and draws the map. */
final class TreasureScreen extends AbstractContainerScreen<TreasureMenu> {
	private static final int W = 212, H = 226;
	private final String from;
	private final BuryScreen.Draft draft;
	private Btn draw;
	private String message = "";
	private boolean bad;
	private long until;

	/** @param from who had hidden it, if this is a treasure that was just found, else empty */
	TreasureScreen(TreasureMenu menu, Inventory bag, String from, BuryScreen.Draft draft) {
		super(menu, bag, Component.literal(from.isEmpty() ? "Treasure chest" : from + "'s treasure"));
		this.from = from;
		this.draft = draft;
		imageWidth = W;
		imageHeight = H;
	}

	void say(String text, boolean bad) { message = text; this.bad = bad; until = Util.getMillis() + 5000; }

	private boolean filled() { for (int i = 0; i < TreasureEntity.SLOTS; i++) if (menu.slots.get(i).hasItem()) return true; return false; }

	@Override protected void init() {
		super.init();
		draw = addRenderableWidget(new Btn(leftPos + 24, topPos + 102, W - 48, 18, "Lock it and draw the map", from.isEmpty() ? Btn.Kind.MAIN : Btn.Kind.QUIET, () -> minecraft.setScreen(new BuryScreen(menu, from, draft))));
		draw.active = filled();
	}

	@Override protected void containerTick() {
		super.containerTick();
		draw.active = filled();
	}

	@Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
		int x = leftPos, y = topPos, w = W - 24;
		Theme.body(g, x, y, W, H, 6);
		Theme.text(g, title.getString(), x + 12, y + 12, w, Theme.BRASS_LIGHT);
		g.fill(x + 12, y + 22, x + W - 12, y + 23, Theme.LINE);
		Theme.text(g, from.isEmpty() ? "Fill it, and it draws a map to itself." : "You found it! It is all yours.", x + 12, y + 29, w, from.isEmpty() ? Theme.DIM : Theme.AMBER);
		for (Slot s : menu.slots) {
			int sx = x + s.x, sy = y + s.y;
			g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff0d0906);
			// The chest is lined with red cloth, the bag is not.
			g.fill(sx, sy, sx + 16, sy + 16, s.index < TreasureEntity.SLOTS ? 0xff331713 : 0xff1f1610);
			g.fill(sx, sy + 16, sx + 17, sy + 17, Theme.LINE);
			g.fill(sx + 16, sy, sx + 17, sy + 16, Theme.LINE);
		}
		Theme.textCenter(g, filled() ? "Whoever has the map can open it." : "Put something into it first.", x + W / 2, y + 125, w, Theme.FAINT);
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
}
