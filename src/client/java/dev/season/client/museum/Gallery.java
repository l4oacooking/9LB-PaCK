package dev.season.client.museum;

import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.museum.Exhibit;
import dev.season.museum.Kinds;
import dev.season.museum.MuseumNet;
import dev.season.museum.Wing;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The collection: the wings of the museum on the left, their showcases on the right, and below them everything about the thing under the mouse. */
final class Gallery extends AbstractWidget {
	private static final int CELL = 21, FOOT = 34, HEAD = 24;
	/** Stay the same while menus are closed and opened. */
	private static Wing wing = Wing.ORES;
	private static String chosen = "";

	private final Map<Wing, ItemStack> icons = new EnumMap<>(Wing.class);
	private final Map<Wing, List<Exhibit>> things = new EnumMap<>(Wing.class);
	private int left, row, scroll;
	private double doors;

	Gallery(int x, int y, int w, int h) {
		super(x, y, w, h, Component.literal("The collection"));
		left = Math.min(130, w * 40 / 100);
		row = Math.max(13, Math.min(19, h / Wing.values().length));
		for (Wing one : Wing.values()) {
			icons.put(one, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(one.icon))));
			things.put(one, one.things.stream().filter(Kinds.all()::contains).toList());
		}
		doors = Math.clamp(doors, 0, mostDoors());
	}

	private double mostDoors() { return Math.max(0, Wing.values().length * row - height); }
	private int gx() { return getX() + left + 8; }
	private int gw() { return width - left - 8; }
	private int gridTop() { return getY() + HEAD; }
	private int gridHeight() { return height - HEAD - FOOT - 3; }
	private int columns() { return Math.max(1, (gw() - 5) / CELL); }
	private int shown() { return Math.max(1, gridHeight() / CELL); }
	private int most() { return Math.max(0, (things.get(wing).size() + columns() - 1) / columns() - shown()); }

	private Wing door(double mx, double my) {
		int i = (int) Math.floor((my - getY() + doors) / row);
		return mx >= getX() && mx < getX() + left && my >= getY() && my < getBottom() && i >= 0 && i < Wing.values().length ? Wing.values()[i] : null;
	}
	private Exhibit at(double mx, double my) {
		int c = (int) Math.floor((mx - gx()) / CELL), r = (int) Math.floor((my - gridTop()) / CELL), i = (scroll + r) * columns() + c;
		return c >= 0 && c < columns() && r >= 0 && r < shown() && i < things.get(wing).size() ? things.get(wing).get(i) : null;
	}

	@Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
		scroll = Math.clamp(scroll, 0, most());
		Wing over = isHovered() ? door(mx, my) : null;
		g.enableScissor(getX(), getY(), getX() + left, getBottom());
		int y = getY() - (int) doors;
		for (Wing w : Wing.values()) { door(g, w, getX(), y, w == over); y += row; }
		g.disableScissor();

		int x = gx();
		List<Exhibit> list = things.get(wing);
		int have = wing.count(Live.FINDS.keySet());
		int used = Theme.textRight(g, have + " of " + list.size(), x + gw(), getY() + 1, 70, have == list.size() ? Theme.AMBER : Theme.DIM);
		Theme.text(g, wing.title, x, getY() + 1, gw() - used - 6, Theme.BRASS_LIGHT);
		Theme.text(g, have == list.size() ? "Complete! " + wing.about : wing.about, x, getY() + 11, gw(), Theme.FAINT);

		Exhibit hot = isHovered() ? at(mx, my) : null;
		for (int r = 0; r < shown(); r++) for (int c = 0; c < columns(); c++) {
			int i = (scroll + r) * columns() + c;
			if (i < list.size()) showcase(g, list.get(i), x + c * CELL, gridTop() + r * CELL, list.get(i) == hot);
		}
		if (most() > 0) {
			int h = shown() * CELL, bar = Math.max(10, h * shown() / (shown() + most())), by = gridTop() + (h - bar) * scroll / most();
			g.fill(getRight() - 3, gridTop(), getRight(), gridTop() + h, 0xff0d0906);
			g.fill(getRight() - 3, by, getRight(), by + bar, Theme.BRASS_DARK);
		}
		Exhibit e = hot != null ? hot : Exhibit.of(chosen);
		if (e == null || e.wing() != wing) e = list.stream().filter(t -> !Live.FINDS.containsKey(t.id())).findFirst().orElse(list.getFirst());
		foot(g, e, x, getBottom() - FOOT, gw());
	}

	private void door(GuiGraphics g, Wing w, int x, int y, boolean hot) {
		boolean on = w == wing;
		int all = things.get(w).size(), have = w.count(Live.FINDS.keySet()), h = row - 1;
		Theme.card(g, x, y, left, h, hot || on);
		if (on) Theme.outline(g, x, y, left, h, Theme.BRASS, Theme.BRASS_DARK, Theme.BRASS_DARK);
		float size = Math.min(1, (h - 2) / 16f);
		Live.item(g, icons.get(w), x + 3, y + (h - 16 * size) / 2, size);
		int tx = x + 6 + (int) (16 * size), ty = y + (h - 9) / 2, used = Theme.textRight(g, have == all ? "all" : have + "/" + all, x + left - 5, ty, 40, have == all ? Theme.AMBER : on ? Theme.DIM : Theme.FAINT);
		Theme.text(g, w.title, tx, ty, left - (tx - x) - used - 9, on ? Theme.TEXT : hot ? Theme.TEXT : Theme.DIM);
		// How full the wing is, along the lower edge.
		if (have > 0) g.fill(x + 1, y + h - 1, x + 1 + (left - 2) * have / all, y + h, have == all ? Theme.AMBER : Theme.BRASS_DARK);
	}

	private void showcase(GuiGraphics g, Exhibit e, int x, int y, boolean hot) {
		MuseumNet.Entry find = Live.FINDS.get(e.id());
		Live.picture(g, find == null ? "niche" : "velvet", x, y, 20, 20);
		g.renderFakeItem(Live.stack(e), x + 2, y + 2);
		// What is missing is only a shadow; what went home again is a little pale.
		if (find == null) g.fill(x + 2, y + 2, x + 18, y + 18, 0xbe140e0a);
		else if (find.where().isEmpty()) g.fill(x + 2, y + 2, x + 18, y + 18, 0x70251b14);
		if (hot || e.id().equals(chosen)) Theme.outline(g, x, y, 20, 20, Theme.BRASS_LIGHT, Theme.BRASS_LIGHT, Theme.BRASS);
	}

	private void foot(GuiGraphics g, Exhibit e, int x, int y, int w) {
		MuseumNet.Entry find = Live.FINDS.get(e.id());
		Theme.card(g, x, y, w, FOOT, false);
		Live.picture(g, find == null ? "niche" : "velvet", x + 5, y + 7, 20, 20);
		g.renderFakeItem(Live.stack(e), x + 7, y + 9);
		int tx = x + 31, room = w - 36, used = Theme.textRight(g, e.rank().title, x + w - 5, y + 4, 60, Live.color(e.rank()));
		Theme.text(g, Live.name(e), tx, y + 4, room - used - 6, Theme.TEXT);
		if (find == null) {
			Theme.text(g, "Still missing in this world", tx, y + 14, room, Theme.DIM);
			Theme.text(g, "The first brings " + Money.text(e.pay()), tx, y + 24, room, Theme.GREEN);
		} else {
			int money = Theme.textRight(g, Money.text(find.pay()), x + w - 5, y + 14, 50, Theme.GREEN);
			Theme.text(g, Live.name(find.who()) + ", day " + find.day(), tx, y + 14, room - money - 6, Theme.DIM);
			Theme.text(g, find.where().isEmpty() ? "Not on show now, the entry stays" : find.where(), tx, y + 24, room, Theme.FAINT);
		}
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (!isMouseOver(e.x(), e.y()) || !isValidClickButton(e.buttonInfo())) return false;
		Wing to = door(e.x(), e.y());
		Exhibit thing = at(e.x(), e.y());
		if (to != null && to != wing) { wing = to; scroll = 0; chosen = ""; } else if (thing != null) chosen = thing.id(); else return true;
		playDownSound(Minecraft.getInstance().getSoundManager());
		return true;
	}

	@Override public boolean mouseScrolled(double mx, double my, double sideways, double up) {
		if (!isMouseOver(mx, my)) return false;
		if (mx < getX() + left && mostDoors() > 0) doors = Math.clamp(doors - up * row, 0, mostDoors());
		else if (mx < getX() + left) { wing = Wing.values()[Math.floorMod(wing.ordinal() - (int) Math.signum(up), Wing.values().length)]; scroll = 0; chosen = ""; }
		else scroll = Math.clamp(scroll - (int) Math.signum(up), 0, most());
		return true;
	}

	@Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
}
