package dev.season.client.concerts;

import dev.season.client.ClientNet;
import dev.season.client.ui.Field;
import dev.season.client.ui.Theme;
import dev.season.concerts.Area;
import dev.season.concerts.Msg;
import dev.season.concerts.Tour;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The marked area: make it fit exactly, see what comes along, pack. */
final class PackScreen extends TruckScreen {
	private static String name = "";

	PackScreen() { super("Pack a stage"); }

	@Override protected String verb() { return "pack"; }
	@Override protected boolean valid() { return TruckMarks.a != null && TruckMarks.b != null && TruckMarks.cargo() == null; }
	@Override protected void ask(boolean really) { if (valid()) ClientNet.send(new Msg.Pack(really, TruckMarks.a, TruckMarks.b, name)); }

	/** Moves the side of the second corner, so the first one stays where it was marked. */
	private void size(int x, int y, int z) {
		BlockPos a = TruckMarks.a, b = TruckMarks.b;
		int dx = x == 0 ? 0 : grow(a.getX(), b.getX(), x), dz = z == 0 ? 0 : grow(a.getZ(), b.getZ(), z);
		if (y != 0) {
			// Always the top, whichever corner is the higher one.
			if (b.getY() >= a.getY()) b = b.above(grow(a.getY(), b.getY(), y)); else a = a.above(grow(b.getY(), a.getY(), y));
		}
		TruckMarks.a = a;
		TruckMarks.b = b.offset(dx, 0, dz);
		again();
	}
	private static int grow(int from, int to, int by) { return by > 0 ? to >= from ? 1 : -1 : to == from ? 0 : to > from ? -1 : 1; }
	private void lift(int by) { if (TruckMarks.a.getY() <= TruckMarks.b.getY()) TruckMarks.a = floor(TruckMarks.a, TruckMarks.b, by); else TruckMarks.b = floor(TruckMarks.b, TruckMarks.a, by); again(); }
	/** Lowers the floor, or raises it until one layer is left. */
	private static BlockPos floor(BlockPos low, BlockPos high, int by) { return by < 0 || low.getY() < high.getY() ? low.above(by) : low; }

	@Override protected void build() {
		Field f = field(cx, cy, cw, 16, "Name of the stage", Tour.NAME);
		f.setValue(name);
		f.setResponder(s -> name = s);
		int y = cy + 21;
		stepper(y, () -> size(-1, 0, 0), () -> size(1, 0, 0));
		stepper(y + 17, () -> size(0, 0, -1), () -> size(0, 0, 1));
		stepper(y + 34, () -> size(0, -1, 0), () -> size(0, 1, 0));
		stepper(y + 51, () -> lift(1), () -> lift(-1));
		reportY = y + 73;
		main = mainButton(cx, cy + ch - 20, cw - 46, 20, "Pack", this::doIt);
		button(cx + cw - 42, cy + ch - 20, 42, 20, "Clear", () -> { TruckMarks.a = TruckMarks.b = null; TruckMarks.report = null; onClose(); });
		changed();
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Area r = TruckMarks.area();
		if (r == null) return;
		int y = cy + 21;
		stepped(g, y, "West to east", "" + r.w());
		stepped(g, y + 17, "North to south", "" + r.d());
		stepped(g, y + 34, "Height", "" + r.h());
		Theme.text(g, "Deeper", cx, y + 55, cw - 62, Theme.DIM);
		answer(g, cy + ch - 24);
	}
}
