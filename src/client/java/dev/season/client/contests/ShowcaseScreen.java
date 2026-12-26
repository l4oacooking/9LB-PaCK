package dev.season.client.contests;

import dev.season.client.ClientNet;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.contests.Msg;
import dev.season.contests.ScreenBlockEntity;
import dev.season.contests.Slide;
import dev.season.contests.Stages;
import dev.season.contests.Wall;
import dev.season.contests.Words;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** The menu of a showcase screen: put on it what one holds, write a line, take it down. */
final class ShowcaseScreen extends PanelScreen {
	private final ScreenBlockEntity panel;
	private Field line;
	private String typed;
	private boolean show;

	ShowcaseScreen(ScreenBlockEntity panel) {
		super("Showcase screen", 290, 190);
		this.panel = panel;
		Slide s = slide();
		show = running(s);
		typed = s == null || show ? "" : s.big();
	}

	private Slide slide() {
		BlockPos corner = Stages.corner(panel.getLevel(), panel.getBlockPos());
		return panel.getLevel().getBlockEntity(corner) instanceof ScreenBlockEntity be ? be.shown() : null;
	}
	private static boolean running(Slide s) { return s != null && s.look() != Slide.Look.STILL; }
	private void send(Msg.Block.What what) { ClientNet.send(new Msg.Block(panel.getBlockPos(), what, typed)); }

	@Override protected void build() {
		line = null;
		if (show) return;
		int y = cy + ch - 18, half = (cw - 3) / 2;
		mainButton(cx, y, half, 18, "Show what I hold", () -> { if (held().isEmpty()) say("Take a photo or a thing into your hand first.", true); else send(Msg.Block.What.SHOW_HAND); });
		button(cx + half + 3, y, cw - half - 3, 18, "Take it down", () -> { typed = ""; send(Msg.Block.What.CLEAR); refresh(); });
		line = field(cx, y - 21, cw - 46, 17, "A line of text", Words.LINE);
		line.setValue(typed);
		line.moveCursorToStart(false);
		line.setResponder(s -> typed = s);
		button(cx + cw - 44, y - 21, 44, 17, "Write", () -> send(Msg.Block.What.WRITE));
	}

	private ItemStack held() { return minecraft.player.getMainHandItem().isEmpty() ? minecraft.player.getOffhandItem() : minecraft.player.getMainHandItem(); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Slide s = slide();
		Wall.Area a = panel.area();
		int foot = show ? 14 : 42, room = ch - foot - 3, h = room, w = Math.min(cw, h * a.width() / a.height());
		h = Math.min(room, w * a.height() / a.width());
		int left = cw - w >= 90 ? cx : cx + (cw - w) / 2;
		if (h >= 16) MenuCanvas.draw(g, s, left, cy + (room - h) / 2, w, h);
		if (cw - w >= 90) {
			// Beside a narrow screen there is room for a hint.
			int x = left + w + 8, tw = cx + cw - x;
			Theme.text(g, a.width() + " x " + a.height() + " panels", x, cy + 1, tw, Theme.TEXT);
			Theme.paragraph(g, "Panels side by side make one screen, up to " + Wall.WIDEST + " x " + Wall.HIGHEST + ".", x, cy + 13, tw, Theme.DIM);
		} else if (s == null) Theme.textCenter(g, a.width() + " x " + a.height() + " panels, still empty", cx + cw / 2, cy + room / 2 - 4, w - 8, Theme.FAINT);
		if (show) Theme.textCenter(g, "A show is running on this screen.", cx + cw / 2, cy + ch - 9, cw, Theme.DIM);
	}

	@Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
		if (line != null && line.isFocused() && e.isConfirmation()) { send(Msg.Block.What.WRITE); return true; }
		return super.keyPressed(e);
	}
	@Override public void tick() {
		super.tick();
		if (panel.isRemoved() || minecraft.player == null || !minecraft.player.isWithinBlockInteractionRange(panel.getBlockPos(), 4)) { onClose(); return; }
		if (show != running(slide())) { show = !show; refresh(); }
	}
}
