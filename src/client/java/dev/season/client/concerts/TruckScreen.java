package dev.season.client.concerts;

import dev.season.client.ui.Btn;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.concerts.Msg;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.FormattedText;

/** A narrow panel at the side, so one sees the stage while changing it. The server says what would happen before anything does. */
abstract class TruckScreen extends PanelScreen {
	private static final int WIDE = 176;
	private int wait = 1;
	private double scroll;
	protected Btn main;
	/** Where the answer of the server is written. */
	protected int reportY;

	protected TruckScreen(String title) { super(title, WIDE, 300); }

	/** Asks the server what would happen, or really does it. */
	protected abstract void ask(boolean really);
	protected abstract String verb();

	@Override protected void place() {
		super.place();
		px = width - pw - 6;
		cx = px + 12;
	}
	/** The world stays bright. */
	@Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

	/** Something is different now: the old answer does not count any more. */
	protected void again() { TruckMarks.report = null; wait = 3; scroll = 0; refresh(); }
	void changed() { if (main != null) main.active = ready(); }
	private boolean ready() { return TruckMarks.report != null && TruckMarks.report.problems().isEmpty(); }

	@Override public void tick() {
		super.tick();
		if (minecraft.player == null || !minecraft.player.isAlive() || !valid()) { onClose(); return; }
		if (wait > 0 && --wait == 0) ask(false);
		// Somebody may have walked into the way meanwhile.
		else if (wait == 0 && minecraft.player.tickCount % 40 == 0) ask(false);
	}
	protected abstract boolean valid();

	protected void doIt() { main.active = false; ask(true); }

	/** Minus and plus at the end of a line, {@link #stepped} draws the rest of it. */
	protected void stepper(int y, Runnable less, Runnable more) {
		button(cx + cw - 58, y, 16, 15, "-", less);
		button(cx + cw - 16, y, 16, 15, "+", more);
	}
	protected void stepped(GuiGraphics g, int y, String label, String value) {
		Theme.text(g, label, cx, y + 4, cw - 62, Theme.DIM);
		Theme.textCenter(g, value, cx + cw - 29, y + 4, 24, Theme.TEXT);
	}

	protected void answer(GuiGraphics g, int bottom) {
		Msg.Report r = TruckMarks.report;
		if (r == null) { Theme.text(g, "Looking...", cx, reportY, cw, Theme.FAINT); return; }
		record Line(FormattedCharSequence text, int color) {}
		List<Line> lines = new ArrayList<>();
		for (String s : r.problems()) for (var l : Theme.font().split(FormattedText.of(s), cw)) lines.add(new Line(l, Theme.RED));
		if (r.problems().isEmpty()) for (var l : Theme.font().split(FormattedText.of("Ready to " + verb() + ": " + r.blocks() + " blocks" + (r.contents() > 0 ? ", " + r.contents() + " of them with contents or settings." : ".")), cw)) lines.add(new Line(l, Theme.GREEN));
		for (String s : r.notes()) for (var l : Theme.font().split(FormattedText.of(s), cw)) lines.add(new Line(l, Theme.DIM));
		scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() * 10 - (bottom - reportY)));
		g.enableScissor(cx, reportY, cx + cw, bottom);
		for (int i = 0; i < lines.size(); i++) g.drawString(Theme.font(), lines.get(i).text, cx, reportY + i * 10 - (int) scroll, lines.get(i).color, false);
		g.disableScissor();
	}
	@Override public boolean mouseScrolled(double x, double y, double sideways, double up) { scroll -= up * 10; return true; }
}
