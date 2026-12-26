package dev.season.client.concerts;

import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.concerts.Area;
import dev.season.concerts.Msg;
import dev.season.concerts.TruckItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The stage stands there as an outline: push it into place, turn it, unfold it. */
final class UnfoldScreen extends TruckScreen {
	private final TruckItem.Cargo cargo;

	UnfoldScreen(TruckItem.Cargo cargo) { super(cargo.name()); this.cargo = cargo; }

	@Override protected String verb() { return "unfold"; }
	@Override protected boolean valid() { return TruckMarks.pinned != null && cargo.equals(TruckMarks.cargo()); }
	@Override protected void ask(boolean really) { if (valid()) ClientNet.send(new Msg.Unfold(really, cargo.id(), TruckMarks.pinned, TruckMarks.turns)); }

	private void push(Direction way) { if (TruckMarks.pinned == null) return; TruckMarks.pinned = TruckMarks.pinned.relative(way); again(); }
	/** Around its middle, so it does not jump away. */
	private void turn(int by) {
		if (TruckMarks.pinned == null) return;
		BlockPos p = TruckMarks.pinned;
		Area old = Area.placed(p.getX(), p.getY(), p.getZ(), cargo.w(), cargo.h(), cargo.d(), TruckMarks.turns);
		TruckMarks.turns = TruckMarks.turns + by & 3;
		TruckMarks.pinned = new BlockPos(old.x0() + Math.floorDiv(old.w() - old.d(), 2), p.getY(), old.z0() + Math.floorDiv(old.d() - old.w(), 2));
		again();
	}

	@Override protected void build() {
		// As one looks at it: up on this cross is away from the player.
		Direction ahead = minecraft.player.getDirection();
		int s = 18, x = cx + 2, y = cy;
		button(x + s, y, s - 1, s - 1, "^", () -> push(ahead));
		button(x, y + s, s - 1, s - 1, "<", () -> push(ahead.getCounterClockWise()));
		button(x + s * 2, y + s, s - 1, s - 1, ">", () -> push(ahead.getClockWise()));
		button(x + s, y + s * 2, s - 1, s - 1, "v", () -> push(ahead.getOpposite()));
		int rx = x + s * 3 + 10, rw = cx + cw - rx;
		button(rx, y, rw, 17, "Turn left", () -> turn(-1));
		button(rx, y + 18, rw, 17, "Turn right", () -> turn(1));
		button(rx, y + 36, rw / 2 - 1, 17, "Up", () -> push(Direction.UP));
		button(rx + rw / 2 + 1, y + 36, rw - rw / 2 - 1, 17, "Down", () -> push(Direction.DOWN));
		reportY = cy + 62;
		main = mainButton(cx, cy + ch - 20, cw, 20, "Unfold", this::doIt);
		changed();
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) { answer(g, cy + ch - 24); }
	@Override public void removed() { super.removed(); TruckMarks.pinned = null; TruckMarks.report = null; }
}
