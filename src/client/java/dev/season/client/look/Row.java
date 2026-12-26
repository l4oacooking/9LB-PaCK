package dev.season.client.look;

import dev.season.Season;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** A big row of the start screen: a picture, a name and what it is for. Presses the button it stands for. */
final class Row extends AbstractButton {
	final AbstractButton from;
	final int order;
	private final Identifier icon;
	private final String name, about;
	private final boolean main;
	/** 0 at rest, 1 with the mouse on it. */
	private float warm;
	private long last;

	Row(AbstractButton from, StartScreen.Kind kind) {
		super(0, 0, 10, 10, from.getMessage());
		this.from = from;
		order = kind.order();
		icon = Season.id("textures/gui/look/" + kind.icon() + ".png");
		main = kind.main();
		name = from.getMessage().getString().replaceAll("[.…]+$", "");
		active = from.active;
		// The only one Minecraft ever switches off here.
		about = active ? kind.about() : "Not possible with this account";
		if (!active) setTooltip(Tooltip.create(Component.translatable("title.multiplayer.disabled")));
	}

	@Override public void onPress(InputWithModifiers input) { from.onPress(input); }

	@Override protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
		boolean hot = active && isHoveredOrFocused(), brass = main && active;
		long now = Util.getMillis();
		float step = Math.min(1, (now - last) / 120f);
		last = now;
		warm = hot ? Math.min(1, warm + step) : Math.max(0, warm - step);

		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		Theme.chip(g, x, y, w, h, 0xff0d0906);
		Theme.chip(g, x + 1, y + 1, w - 2, h - 2, brass ? hot ? 0xfffff0c4 : Theme.BRASS_LIGHT : hot ? Theme.BRASS_LIGHT : active ? Theme.BRASS_DARK : Theme.LINE);
		g.fill(x + 2, y + 2, x + w - 2, y + h - 2, brass ? hot ? 0xffe6bd62 : Theme.BRASS : active ? hot ? 0xff4d3a29 : 0xff3a2b1f : 0xff2b211a);
		g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0x30000000);

		int box = Math.min(20, h - 6), by = y + (h - box) / 2, ix = x + 5;
		boolean picture = box >= 16;
		if (picture) {
			Theme.chip(g, ix, by, box, box, brass ? 0xff5a3a16 : Theme.SCREEN);
			g.blit(RenderPipelines.GUI_TEXTURED, icon, ix + (box - 16) / 2, by + (box - 16) / 2, 0, 0, 16, 16, 16, 16);
		}
		int tx = picture ? ix + box + 7 : x + 8, room = x + w - 16 - tx;
		boolean two = h >= 24 && !about.isEmpty();
		int gap = h < 28 ? 10 : 11, ty = y + (h - (two ? gap + 8 : 8)) / 2;
		Theme.text(g, name, tx, ty, room, !active ? Theme.FAINT : brass ? 0xff2a1a0c : Theme.TEXT);
		if (two) Theme.text(g, about, tx, ty + gap, room, !active ? Theme.FAINT : brass ? 0xff6b4a1c : Theme.DIM);

		// An arrow that leans towards where it leads.
		int ax = x + w - 12 + Math.round(warm * 2), ay = y + h / 2 - 3, ink = !active ? Theme.LINE : brass ? 0xff5a3a16 : hot ? Theme.BRASS_LIGHT : Theme.BRASS_DARK;
		for (int i = 0; i < 7; i++) { int d = 3 - Math.abs(3 - i); g.fill(ax + d, ay + i, ax + d + 2, ay + i + 1, ink); }
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
}
