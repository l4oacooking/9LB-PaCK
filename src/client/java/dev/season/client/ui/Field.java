package dev.season.client.ui;

import java.util.OptionalLong;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A line to type into. The hint is shown while it is empty. */
public final class Field extends EditBox {
	private final String hint;

	public Field(int x, int y, int w, int h, String hint, int most) {
		super(Theme.font(), x, y, w, h, Component.literal(hint));
		this.hint = hint;
		setMaxLength(most);
		setTextColor(Theme.TEXT);
		setTextShadow(false);
	}

	/** Only digits can be typed. */
	public static Field number(int x, int y, int w, int h, String hint) {
		Field f = new Field(x, y, w, h, hint, 12);
		f.setFilter(s -> s.chars().allMatch(c -> c >= '0' && c <= '9'));
		return f;
	}

	/** The number typed so far, if any. */
	public OptionalLong number() { try { return OptionalLong.of(Long.parseLong(getValue())); } catch (NumberFormatException e) { return OptionalLong.empty(); } }

	/** Hides the vanilla frame but keeps the space inside it. */
	@Override public boolean isBordered() { return false; }
	@Override public int getInnerWidth() { return width - 8; }

	@Override public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		Theme.chip(g, x, y, w, h, isFocused() ? Theme.BRASS : isHovered() ? Theme.BRASS_DARK : Theme.LINE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xff0d0906);
		if (getValue().isEmpty() && !isFocused()) Theme.text(g, hint, x + 4, y + (h - 8) / 2, w - 8, Theme.FAINT);
		// The game draws only the text here, 4 pixels in and in the middle.
		super.renderWidget(g, mouseX, mouseY, partial);
	}
}
