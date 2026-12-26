package dev.season.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** A button. Brass for the one thing to do next, quiet for the others, red for what cannot be undone. */
public final class Btn extends AbstractButton {
	public enum Kind { MAIN, QUIET, DANGER }

	private final Runnable action;
	public Kind kind;
	/** Shown as chosen, for tabs and switches. */
	public boolean on;

	public Btn(int x, int y, int w, int h, String label, Kind kind, Runnable action) {
		super(x, y, w, h, Component.literal(label));
		this.kind = kind;
		this.action = action;
	}

	public void label(String s) { if (!getMessage().getString().equals(s)) setMessage(Component.literal(s)); }

	@Override public void onPress(InputWithModifiers input) { action.run(); }

	@Override protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		boolean hot = active && isHovered();
		int face = !active ? 0xff2b211a : kind == Kind.MAIN || on ? hot ? 0xffffe2a0 : Theme.BRASS : kind == Kind.DANGER ? hot ? 0xffd8604a : 0xffa8402e : hot ? 0xff4d3a29 : 0xff3a2b1f;
		int ink = !active ? Theme.FAINT : kind == Kind.MAIN || on ? 0xff2a1a0c : Theme.TEXT;
		Theme.chip(g, x, y, w, h, 0xff0d0906);
		Theme.chip(g, x + 1, y + 1, w - 2, h - 2, face);
		if (active) g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x40ffffff);
		Theme.textCenter(g, getMessage().getString(), x + w / 2, y + (h - 8) / 2, w - 6, ink);
		if (isFocused() && Theme.keyboard()) Theme.outline(g, x - 1, y - 1, w + 2, h + 2, Theme.AMBER, Theme.AMBER, Theme.AMBER);
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
}
