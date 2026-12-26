package dev.season.client.contests;

import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import dev.season.contests.Words;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Handing in for one category: who, a few words, and a thing from the pockets. The thing itself stays there. */
final class HandInScreen extends AppScreen implements Live.Watcher {
	private static final int CELL = 18, FACE = 14, COLUMNS = 9;
	private final int id, category;
	private UUID who;
	private String text;
	private int slot;
	private Field typing;
	private Btn send, remove;
	/** The host has pressed "Remove" once, at this moment. Everything handed in for the category goes with it. */
	private long asked;
	private int facesY, gridY, gridRows;

	HandInScreen(int id, int category) {
		super(Contests.APP, "Hand in");
		this.id = id;
		this.category = category;
		Msg.CategoryView c = view();
		boolean there = c != null && c.mine().there();
		who = there ? c.mine().who() : c != null && c.mode() == Mode.THING ? Live.me() : null;
		text = there ? c.mine().text() : "";
		slot = there && !c.mine().thing().isEmpty() ? Msg.HandIn.KEEP : Msg.HandIn.NONE;
	}

	private Msg.CategoryView view() { Msg.View v = Live.get(id); return v == null ? null : v.categories().stream().filter(c -> c.id() == category).findFirst().orElse(null); }

	@Override protected void back() { minecraft.setScreen(new ContestPage(id)); }
	@Override public void changed() {
		Msg.View v = Live.get(id);
		if (v == null || v.on() || view() == null) { back(); if (v != null && v.on()) Live.say("The show has begun, the envelopes are closed", true); return; }
		if (typing == null || !typing.isFocused()) refresh();
	}

	/** Slot of the inventory at this place of the grid: the pockets first, the hotbar below them, like everywhere. */
	private int slotAt(int i) { return i < 27 ? i + 9 : i - 27; }
	private int faces() { return Math.max(1, cw / (FACE + 4)); }
	private int faceRows() { return Math.min(2, (Live.state.people().size() + faces() - 1) / faces()); }

	@Override protected void build() {
		Msg.CategoryView c = view();
		if (c == null) return;
		Msg.View v = Live.get(id);
		boolean host = Live.host(v), rich = c.mode() == Mode.RICHEST;
		int y = cy + ch;
		int buttons = 1 + (c.mine().there() ? 1 : 0) + (host ? 1 : 0), small = 60;
		int x = cx, w = cw - (buttons - 1) * (small + 2);
		y -= 18;
		if (host) {
			remove = dangerButton(x, y, small, 18, asked == 0 ? "Remove" : "Really?", () -> { if (asked == 0) { asked = Util.getMillis(); remove.label("Really?"); return; } Live.act(v, Msg.Act.REMOVE_CATEGORY, category, ""); back(); });
			x += small + 2;
		}
		if (c.mine().there()) { button(x, y, small, 18, "Take back", () -> { Live.act(v, Msg.Act.TAKE_BACK, category, ""); back(); }); x += small + 2; }
		if (rich) { gridRows = 0; facesY = cy + 40; return; }
		send = mainButton(x, y, w, 18, "Hand it in", this::send);
		facesY = cy + 23;
		int fy = facesY + faceRows() * (FACE + 4) + 2;
		typing = field(cx, fy, cw, 16, c.mode() == Mode.THING ? "Its name, like \"Sunset at the spawn\"" : "Why? A few words", Words.LINE);
		typing.setValue(text);
		typing.moveCursorToStart(false);
		typing.setResponder(s -> text = s);
		gridY = fy + 30;
		gridRows = Math.clamp((y - 3 - gridY) / CELL, 0, 4);
		ready();
	}

	@Override public void tick() { super.tick(); if (asked != 0 && Util.getMillis() - asked > 4000) { asked = 0; if (remove != null) remove.label("Remove"); } }
	private void ready() { Msg.CategoryView c = view(); if (send != null && c != null) send.active = who != null && (c.mode() != Mode.THING || slot != Msg.HandIn.NONE); }
	private void send() { ClientNet.send(new Msg.HandIn(id, category, who, text, slot)); back(); }

	private int gridX() { return cx + (cw - COLUMNS * CELL) / 2; }
	/** With little room the hotbar is shown first, because that is where a photo comes from. */
	private int place(int row, int column) { return (4 - gridRows + row) * COLUMNS + column; }

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Msg.CategoryView c = view();
		if (c == null) return;
		Theme.text(g, c.name(), cx + 1, cy, cw - 2, Theme.BRASS_LIGHT);
		if (c.mode() == Mode.RICHEST) { Theme.paragraph(g, "The bank looks into its books when the show begins: the three with the most money are on the screen, the richest gets the trophy. Borrowed money does not count.", cx + 1, cy + 14, cw - 2, Theme.DIM); return; }
		Msg.Person chosen = person(who);
		Theme.text(g, c.mode() == Mode.THING ? "Made by " + (chosen == null ? "?" : chosen.name()) : chosen == null ? "Who is it? Click a face" : "Your choice: " + chosen.name(), cx + 1, cy + 11, cw - 2, chosen == null ? Theme.AMBER : Theme.TEXT);
		List<Msg.Person> all = Live.state.people();
		for (int i = 0; i < Math.min(all.size(), faces() * faceRows()); i++) {
			int x = cx + 2 + i % faces() * (FACE + 4), y = facesY + 1 + i / faces() * (FACE + 4);
			boolean on = all.get(i).who().equals(who), hot = mx >= x - 1 && mx < x + FACE + 1 && my >= y - 1 && my < y + FACE + 1;
			if (on || hot) Theme.chip(g, x - 2, y - 2, FACE + 4, FACE + 4, on ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
			Live.face(g, all.get(i).who(), x, y, FACE);
			if (hot) g.setTooltipForNextFrame(net.minecraft.network.chat.Component.literal(all.get(i).name()), mx, my);
		}
		boolean keeps = slot == Msg.HandIn.KEEP;
		Theme.text(g, keeps ? "Handed in. Or something else:" : c.mode() == Mode.THING ? "Show this. You keep it:" : "A photo of it, if you have one:", cx + 1, gridY - 11, cw - 22, Theme.DIM);
		if (keeps) g.renderItem(c.mine().thing(), cx + cw - 17, gridY - 17);
		Inventory pockets = minecraft.player.getInventory();
		for (int r = 0; r < gridRows; r++) for (int col = 0; col < COLUMNS; col++) {
			int s = slotAt(place(r, col)), x = gridX() + col * CELL, y = gridY + r * CELL;
			ItemStack stack = pockets.getItem(s);
			boolean on = s == slot, hot = !stack.isEmpty() && mx >= x && mx < x + CELL && my >= y && my < y + CELL;
			g.fill(x, y, x + CELL - 1, y + CELL - 1, on ? Theme.BRASS_LIGHT : hot ? Theme.BRASS_DARK : 0xff0d0906);
			g.fill(x + 1, y + 1, x + CELL - 2, y + CELL - 2, on ? 0xff5a4526 : hot ? Theme.CARD_HOT : 0xff1d150f);
			if (stack.isEmpty()) continue;
			g.renderItem(stack, x + 1, y + 1);
			if (hot) g.setTooltipForNextFrame(stack.getHoverName(), mx, my);
		}
	}

	private static Msg.Person person(UUID who) { return Live.state.people().stream().filter(p -> p.who().equals(who)).findFirst().orElse(null); }

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		Msg.CategoryView c = view();
		if (c != null && c.mode() != Mode.RICHEST) {
			int col = (int) Math.floor((e.x() - cx) / (FACE + 4)), row = (int) Math.floor((e.y() - facesY) / (FACE + 4)), i = row * faces() + col;
			if (e.x() >= cx && col < faces() && e.y() >= facesY && row < faceRows() && i < Live.state.people().size()) { who = Live.state.people().get(i).who(); click(); return true; }
			col = (int) Math.floor((e.x() - gridX()) / CELL);
			row = (int) Math.floor((e.y() - gridY) / CELL);
			if (col >= 0 && col < COLUMNS && row >= 0 && row < gridRows) {
				int s = slotAt(place(row, col));
				// A second click takes it away again.
				if (s == slot) slot = Msg.HandIn.NONE; else if (!minecraft.player.getInventory().getItem(s).isEmpty()) slot = s;
				click();
				return true;
			}
		}
		return super.mouseClicked(e, twice);
	}
	private void click() { AbstractWidget.playButtonClickSound(minecraft.getSoundManager()); ready(); }
}
