package dev.season.client.concerts;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.concerts.GateBlockEntity;
import dev.season.concerts.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The owner's menu of a ticket gate. */
final class GateScreen extends PanelScreen {
	private final BlockPos at;
	private final List<Msg.Person> people;
	private final List<UUID> guests;
	private String name, price;

	GateScreen(GateBlockEntity gate, List<Msg.Person> people) {
		super("Ticket gate", 250, 216);
		this.at = gate.getBlockPos();
		this.people = people;
		guests = new ArrayList<>(gate.guests());
		name = gate.name().equals("Tickets") ? "" : gate.name();
		price = "" + gate.price();
	}

	private GateBlockEntity gate() { return minecraft.level != null && minecraft.level.getBlockEntity(at) instanceof GateBlockEntity g ? g : null; }
	@Override public void tick() { super.tick(); if (gate() == null || minecraft.player == null || minecraft.player.distanceToSqr(at.getCenter()) > 100) onClose(); }

	private void save() {
		long p;
		try { p = Long.parseLong(price); } catch (NumberFormatException e) { p = 0; }
		ClientNet.send(new Msg.GateSet(at, name, p, guests));
	}

	@Override protected void build() {
		int half = (cw - 8) * 3 / 5;
		Field n = field(cx, cy + 11, half, 18, "Tickets", GateBlockEntity.NAME);
		n.setValue(name);
		n.setResponder(s -> name = s);
		Field p = numberField(cx + half + 8, cy + 11, cw - half - 8, 18, "0 = free");
		p.setMaxLength(7);
		p.setValue(price);
		p.setResponder(s -> price = s);
		var list = rows(cx, cy + 48, cw, ch - 48 - 40, 17, this::row, q -> { if (!guests.remove(q.id())) guests.add(q.id()); });
		list.empty = "Friends who have played here appear in this list. Choose who goes in for free.";
		list.set(people);
		mainButton(cx + cw - 70, cy + ch - 20, 70, 20, "Save", this::save);
	}
	private void row(GuiGraphics g, Msg.Person p, int x, int y, int w, int h, boolean hot) {
		boolean in = guests.contains(p.id());
		Theme.chip(g, x + 4, y + 4, 9, 9, in ? Theme.BRASS : Theme.LINE);
		if (in) { g.fill(x + 6, y + 8, x + 8, y + 11, Theme.INK); g.fill(x + 8, y + 6, x + 11, y + 9, Theme.INK); } else g.fill(x + 5, y + 5, x + 12, y + 12, 0xff0d0906);
		int f = Theme.textRight(g, in ? "Free" : "Pays", x + w - 6, y + 5, 40, in ? Theme.GREEN : Theme.FAINT);
		Theme.text(g, p.name(), x + 18, y + 5, w - 30 - f, Theme.TEXT);
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		GateBlockEntity gate = gate();
		int half = (cw - 8) * 3 / 5;
		Theme.text(g, "Name on the sign", cx, cy, half, Theme.DIM);
		Theme.text(g, "Price", cx + half + 8, cy, cw - half - 8, Theme.DIM);
		Theme.text(g, "Who goes in for free", cx, cy + 36, cw, Theme.DIM);
		if (gate == null) return;
		Theme.text(g, "Earned here", cx, cy + ch - 33, cw - 80, Theme.DIM);
		Theme.big(g, Money.text(gate.earned()), cx, cy + ch - 18, 1.5f, Theme.GREEN);
	}
}
