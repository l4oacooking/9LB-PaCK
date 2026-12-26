package dev.season.client.jobs;

import dev.season.client.ui.Theme;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Things in small slots to choose from, as many side by side as fit. */
final class ItemGrid extends AbstractWidget {
	private static final int CELL = 18;
	private final Consumer<ItemStack> choose;
	private List<ItemStack> items = List.of();
	private int row;
	private boolean dragging;

	ItemGrid(int x, int y, int w, int h, Consumer<ItemStack> choose) {
		super(x, y, w, h, Component.empty());
		this.choose = choose;
	}

	void set(List<ItemStack> list) { items = list; row = Math.clamp(row, 0, most()); }
	void toTop() { row = 0; }

	private int columns() { return (width - 6) / CELL; }
	private int shown() { return height / CELL; }
	private int most() { return Math.max(0, (items.size() + columns() - 1) / columns() - shown()); }
	private int left() { return getX() + (width - 6 - columns() * CELL) / 2; }

	private int at(double mx, double my) {
		int c = (int) Math.floor((mx - left()) / CELL), r = (int) Math.floor((my - getY()) / CELL), i = (row + r) * columns() + c;
		return c >= 0 && c < columns() && r >= 0 && r < shown() && i < items.size() ? i : -1;
	}

	@Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
		int hot = isHovered() ? at(mx, my) : -1;
		for (int r = 0; r < shown(); r++) for (int c = 0; c < columns(); c++) {
			int i = (row + r) * columns() + c, x = left() + c * CELL, y = getY() + r * CELL;
			slot(g, x, y, CELL - 1, i == hot);
			if (i < items.size()) g.renderFakeItem(items.get(i), x + 1, y + 1);
		}
		if (items.isEmpty()) Theme.textCenter(g, "Nothing with this name", getX() + width / 2, getY() + height / 2 - 4, width, Theme.DIM);
		if (most() > 0) {
			int h = shown() * CELL, bar = Math.max(10, h * shown() / (shown() + most())), y = getY() + (h - bar) * row / most();
			g.fill(getRight() - 4, getY(), getRight() - 1, getY() + h, 0xff0d0906);
			g.fill(getRight() - 4, y, getRight() - 1, y + bar, dragging ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
		}
		if (hot >= 0) g.setTooltipForNextFrame(items.get(hot).getHoverName(), mx, my);
	}

	/** A little recess for a thing, {@code size} pixels wide. */
	static void slot(GuiGraphics g, int x, int y, int size, boolean hot) {
		g.fill(x, y, x + size, y + size, hot ? Theme.BRASS_DARK : 0xff0d0906);
		g.fill(x + 1, y + 1, x + size, y + size, hot ? Theme.BRASS : Theme.LINE);
		g.fill(x + 1, y + 1, x + size - 1, y + size - 1, hot ? Theme.CARD_HOT : 0xff1d150f);
	}

	private void drag(double my) { if (most() > 0) row = Math.clamp(Math.round((my - getY()) / (shown() * CELL) * (most() + shown()) - shown() / 2.0), 0, most()); }

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (!active || !visible || !isMouseOver(e.x(), e.y()) || !isValidClickButton(e.buttonInfo())) return false;
		if (most() > 0 && e.x() >= getRight() - 6) { dragging = true; drag(e.y()); return true; }
		int i = at(e.x(), e.y());
		if (i < 0) return true;
		playDownSound(Minecraft.getInstance().getSoundManager());
		choose.accept(items.get(i));
		return true;
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (dragging) drag(e.y()); return dragging; }
	@Override public boolean mouseReleased(MouseButtonEvent e) { boolean was = dragging; dragging = false; return was; }

	@Override public boolean mouseScrolled(double mx, double my, double sideways, double up) {
		if (!visible || !isMouseOver(mx, my)) return false;
		row = Math.clamp(row - (int) Math.signum(up) * 2, 0, most());
		return true;
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) {}
}
