package dev.season.client.ui;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A list that scrolls. Every row is a card that can be clicked; what is on it is drawn by {@link Painter}. */
public final class Rows<T> extends AbstractWidget {
	@FunctionalInterface public interface Painter<T> { void draw(GuiGraphics g, T item, int x, int y, int w, int h, boolean hot); }

	private final int row;
	private final Painter<T> painter;
	private final Consumer<T> click;
	private List<T> items = List.of();
	private double scroll;
	private boolean dragging;
	/** Shown in the middle while there is nothing in the list. Say what to do. */
	public String empty = "";

	/** @param row height of one row @param click null = rows cannot be clicked */
	public Rows(int x, int y, int w, int h, int row, Painter<T> painter, Consumer<T> click) {
		super(x, y, w, h, Component.empty());
		this.row = row;
		this.painter = painter;
		this.click = click;
	}

	/** Cheap: call it every frame or whenever the state changes. Keeps the place in the list. */
	public void set(List<T> items) { this.items = items; scroll = Math.clamp(scroll, 0, most()); }
	public List<T> items() { return items; }
	public double scroll() { return scroll; }
	public void scroll(double to) { scroll = Math.clamp(to, 0, most()); }

	private int step() { return row + 2; }
	private double most() { return Math.max(0, items.size() * step() - 2 - height); }
	private int rowWidth() { return width - (most() > 0 ? 6 : 0); }

	private int at(double mx, double my) {
		if (mx < getX() || mx >= getX() + rowWidth() || my < getY() || my >= getBottom()) return -1;
		double y = my - getY() + scroll;
		int i = (int) (y / step());
		return i < items.size() && y - i * step() < row ? i : -1;
	}

	@Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
		if (items.isEmpty()) {
			int w = Math.min(width - 12, 190), h = Theme.font().wordWrapHeight(Component.literal(empty), w);
			g.drawWordWrap(Theme.font(), Component.literal(empty), getX() + (width - w) / 2, getY() + Math.max(4, (height - h) / 2), w, Theme.DIM, false);
			return;
		}
		int hot = isHovered() ? at(mx, my) : -1;
		g.enableScissor(getX(), getY(), getRight(), getBottom());
		for (int i = Math.max(0, (int) (scroll / step())); i < items.size(); i++) {
			int y = getY() + i * step() - (int) scroll;
			if (y >= getBottom()) break;
			Theme.card(g, getX(), y, rowWidth(), row, i == hot && click != null);
			painter.draw(g, items.get(i), getX(), y, rowWidth(), row, i == hot);
		}
		g.disableScissor();
		if (most() > 0) {
			int bar = Math.max(12, (int) ((double) height * height / (height + most()))), by = getY() + (int) ((height - bar) * scroll / most());
			g.fill(getRight() - 4, getY(), getRight() - 1, getBottom(), 0xff0d0906);
			g.fill(getRight() - 4, by, getRight() - 1, by + bar, dragging ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
		}
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (!active || !visible || !isMouseOver(e.x(), e.y()) || !isValidClickButton(e.buttonInfo())) return false;
		if (most() > 0 && e.x() >= getRight() - 6) { dragging = true; return true; }
		int i = at(e.x(), e.y());
		if (i < 0 || click == null) return true;
		playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());
		click.accept(items.get(i));
		return true;
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return false;
		scroll(scroll + dy * (height + most()) / height);
		return true;
	}

	@Override public boolean mouseReleased(MouseButtonEvent e) { boolean was = dragging; dragging = false; return was; }

	@Override public boolean mouseScrolled(double mx, double my, double sideways, double up) {
		if (!visible || !isMouseOver(mx, my) || most() == 0) return false;
		scroll(scroll - up * step());
		return true;
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) {}
}
