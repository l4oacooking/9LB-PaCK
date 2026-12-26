package dev.season.client.museum;

import dev.season.client.ui.SeasonScreen;
import dev.season.client.ui.Theme;
import dev.season.museum.Hunt;
import dev.season.museum.MuseumNet;
import dev.season.museum.Sketch;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/** An unfolded treasure map: the drawing, and a slip of paper with its name, the riddle and what else is known. */
final class MapScreen extends SeasonScreen {
	private static final int GAP = 6, STAMP = 0xff9c2b1e;
	private final MuseumNet.Picture map;
	private final long since = Util.getMillis();
	private int slip;
	private double scroll;

	MapScreen(MuseumNet.Picture map) { super(map.title()); this.map = map; }

	@Override protected void place() {
		slip = Math.min(150, width - Sketch.SIZE - GAP - 8);
		cw = pw = Sketch.SIZE + GAP + slip;
		ch = ph = Sketch.SIZE;
		cx = px = (width - pw) / 2;
		cy = py = (height - ph) / 2;
	}
	@Override protected void frame(GuiGraphics g, int mouseX, int mouseY) {}
	@Override protected void build() {}

	/** 0 to 1 while it is being unfolded. */
	private float open() { float t = Math.min(1, (Util.getMillis() - since) / 220f); return 1 - (1 - t) * (1 - t); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		float t = open();
		g.pose().pushMatrix();
		g.pose().translate(cx + Sketch.SIZE / 2f, cy);
		g.pose().scale(.15f + .85f * t, 1);
		g.pose().translate(-cx - Sketch.SIZE / 2f, -cy);
		// The shadow of the paper on whatever is behind it.
		g.fill(cx + 7, cy + 8, cx + Sketch.SIZE - 1, cy + Sketch.SIZE, 0x55000000);
		g.blit(RenderPipelines.GUI_TEXTURED, Sheets.map(map), cx, cy, 0, 0, Sketch.SIZE, Sketch.SIZE, Sketch.SIZE, Sketch.SIZE);
		if (map.state() != Hunt.State.OPEN) stamp(g, map.state() == Hunt.State.FOUND ? "FOUND" : "TAKEN BACK", map.state() == Hunt.State.FOUND ? "by " + map.finder() + ", day " + map.foundDay() : "It leads nowhere now");
		g.pose().popMatrix();
		if (t > .6f) slip(g, cx + Sketch.SIZE + GAP);
	}

	/** Like pressed on with a rubber stamp, a little crooked. */
	private void stamp(GuiGraphics g, String big, String small) {
		float size = Math.min(3, 116f / font.width(big));
		int w = Math.max((int) (font.width(big) * size), Math.min(130, font.width(small))) + 16, h = (int) (9 * size) + 22;
		g.pose().pushMatrix();
		g.pose().translate(cx + Sketch.SIZE / 2f, cy + Sketch.SIZE / 2f);
		g.pose().rotate((float) Math.toRadians(-13));
		g.pose().translate(-w / 2f, -h / 2f);
		g.fill(1, 1, w - 1, h - 1, 0x90ead9b4);
		Theme.outline(g, 0, 0, w, h, STAMP, STAMP, STAMP);
		Theme.outline(g, 2, 2, w - 4, h - 4, STAMP, STAMP, STAMP);
		Theme.big(g, big, (int) (w - font.width(big) * size) / 2, 6, size, STAMP);
		Theme.textCenter(g, small, w / 2, h - 13, 130, STAMP);
		g.pose().popMatrix();
	}

	private List<FormattedCharSequence> lines(String s, int w) { return font.split(FormattedText.of(s), w); }

	private void slip(GuiGraphics g, int x) {
		int h = Sketch.SIZE, left = x + 9, w = slip - 18, y = cy + 11;
		g.fill(x + 4, cy + 5, x + slip + 2, cy + h + 2, 0x55000000);
		g.blit(RenderPipelines.GUI_TEXTURED, Sheets.sheet(slip, h, 9), x, cy, 0, 0, slip, h, slip, h);
		y += Theme.paragraph(g, map.title(), left, y, w, Theme.INK) + 1;
		y += Theme.paragraph(g, "Drawn by " + map.by() + " on day " + map.day(), left, y, w, Theme.INK_SOFT) + 3;
		g.fill(left, y, left + w, y + 1, 0x806e5334);
		y += 5;

		String end = map.depth() + "." + (map.walk().isEmpty() ? "" : "\n" + map.walk() + ".") ;
		List<FormattedCharSequence> foot = lines(end, w), text = lines(map.riddle().isEmpty() ? "No riddle. The X has to be enough." : map.riddle(), w);
		// How it works, if the riddle leaves room for it.
		List<FormattedCharSequence> how = lines(end + "\nThe chest opens for whoever carries this map.", w);
		if (map.state() == Hunt.State.OPEN && (how.size() + text.size()) * 10 <= cy + h - 18 - y) foot = how;
		int bottom = cy + h - 11 - foot.size() * 10;
		g.fill(left, bottom - 5, left + w, bottom - 4, 0x806e5334);
		for (int i = 0; i < foot.size(); i++) g.drawString(font, foot.get(i), left, bottom + i * 10, Theme.INK_SOFT, false);

		// The riddle gets what is left and can be scrolled if that is not enough.
		int room = (bottom - 7 - y) / 10 * 10;
		int more = Math.max(0, text.size() * 10 - room);
		scroll = Math.clamp(scroll, 0, more);
		g.enableScissor(left, y, left + w, y + room);
		for (int i = 0; i < text.size(); i++) g.drawString(font, text.get(i), left, y + i * 10 - (int) scroll, map.riddle().isEmpty() ? Theme.INK_SOFT : Theme.INK, false);
		g.disableScissor();
		if (more > 0) {
			int bar = Math.max(8, room * room / (room + more)), by = y + (int) ((room - bar) * scroll / more);
			g.fill(x + slip - 7, y, x + slip - 6, y + room, 0x406e5334);
			g.fill(x + slip - 7, by, x + slip - 6, by + bar, Theme.INK_SOFT);
		}
	}

	/** A click beside the paper folds it up. */
	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		if (e.x() < cx || e.x() >= cx + cw || e.y() < cy || e.y() >= cy + ch) onClose();
		return true;
	}
	@Override public boolean mouseScrolled(double mx, double my, double sideways, double up) { scroll -= up * 10; return true; }
}
