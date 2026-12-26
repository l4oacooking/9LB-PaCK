package dev.season.client.events;

import com.mojang.blaze3d.platform.InputConstants;
import dev.season.client.ui.Theme;
import dev.season.events.Paper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The newspaper page. It is longer than the phone, so it scrolls: wheel, bar, arrow keys, or pull it with the mouse. */
final class PaperView extends AbstractWidget {
	private static final int BAR = 7;
	private final Press press = new Press();
	private Paper paper;
	private double scroll, shown;
	private int dragging;

	PaperView(int x, int y, int w, int h) { super(x, y, w, h, Component.empty()); }

	void set(Paper.Page page, double at) { paper = Paper.set(page, width - BAR, press); scroll = shown = Math.clamp(at, 0, most()); }
	double scroll() { return scroll; }
	private double most() { return paper == null ? 0 : Math.max(0, paper.height() - height); }
	private void to(double y) { scroll = Math.clamp(y, 0, most()); }

	@Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
		if (paper == null) return;
		// Glides to where it should be.
		shown += (scroll - shown) * Math.min(1, partial * .45);
		if (Math.abs(scroll - shown) < .6) shown = scroll;
		int x = getX(), y = getY(), w = width - BAR, up = (int) Math.round(shown);
		g.enableScissor(x, y, x + w, y + height);
		Press.sheet(g, x, y, w, height, up);
		press.g = g;
		paper.draw(press, x, y - up, y, y + height);
		// The fold in the middle, a darker rim, and a shadow where the page goes on.
		int fold = y - up + paper.height() / 2;
		g.fillGradient(x, fold - 7, x + w, fold, 0x00503a1c, 0x24503a1c);
		g.fillGradient(x, fold, x + w, fold + 5, 0x30ffffff, 0x00ffffff);
		g.fill(x, y, x + 1, y + height, 0x40503a1c);
		g.fill(x + w - 1, y, x + w, y + height, 0x50503a1c);
		if (up > 0) g.fillGradient(x, y, x + w, y + 9, 0x60201408, 0x00201408);
		if (up < most()) g.fillGradient(x, y + height - 9, x + w, y + height, 0x00201408, 0x60201408);
		g.disableScissor();
		if (most() <= 0) return;
		int bar = Math.max(14, (int) ((double) height * height / paper.height())), by = y + (int) ((height - bar) * shown / most());
		g.fill(getRight() - 4, y, getRight() - 1, y + height, 0xff0d0906);
		g.fill(getRight() - 4, by, getRight() - 1, by + bar, dragging == 2 ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (!isMouseOver(e.x(), e.y()) || !isValidClickButton(e.buttonInfo())) return false;
		dragging = e.x() >= getRight() - BAR ? 2 : 1;
		return true;
	}
	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (dragging == 0) return false;
		to(dragging == 2 ? scroll + dy * paper.height() / height : scroll - dy);
		shown = scroll;
		return true;
	}
	@Override public boolean mouseReleased(MouseButtonEvent e) { boolean was = dragging > 0; dragging = 0; return was; }
	@Override public boolean mouseScrolled(double mx, double my, double sideways, double up) { if (!isMouseOver(mx, my) || most() <= 0) return false; to(scroll - up * 34); return true; }

	/** Called by the screen, so that nobody has to click on the page first. */
	boolean key(KeyEvent e) {
		double by = switch (e.key()) { case InputConstants.KEY_DOWN -> 24; case InputConstants.KEY_UP -> -24; case InputConstants.KEY_PAGEDOWN, InputConstants.KEY_SPACE -> height - 20; case InputConstants.KEY_PAGEUP -> 20 - height; case InputConstants.KEY_HOME -> -1e6; case InputConstants.KEY_END -> 1e6; default -> 0; };
		if (by != 0) to(scroll + by);
		return by != 0;
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) {}
}
