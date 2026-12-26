package dev.season.client.museum;

import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.museum.MuseumNet;
import net.minecraft.client.gui.GuiGraphics;

/** The app "Museum": the collection, who found most, and the treasure hunts. */
final class MuseumScreen extends AppScreen implements Watching {
	private static int tab;
	private Rows<?> list;
	private int top;

	MuseumScreen() { super(MuseumNet.APP, "Museum"); }

	@Override protected boolean wide() { return true; }

	/** Something changed. The place in a list stays. */
	@Override public void changed() { double at = list == null ? 0 : list.scroll(); refresh(); if (list != null) list.scroll(at); }

	private boolean closed() { return Live.state.desk().isEmpty() && Live.FINDS.isEmpty(); }

	@Override protected void build() {
		list = null;
		top = tabs(tab, i -> { tab = i; list = null; refresh(); }, "Collection", "Finders", "Treasure hunts");
		int y = cy + top, h = ch - top;
		if (Live.state == null) return;
		if (tab == 0 && !closed()) addRenderableWidget(new Gallery(cx, y, cw, h));
		if (tab == 1) list = addRenderableWidget(Pages.finders(cx, y, cw, h));
		if (tab == 2) {
			Rows<MuseumNet.Dig> rows = addRenderableWidget(Pages.digs(cx, y + 13, cw, h - 13));
			rows.set(Live.state.digs());
			list = rows;
		}
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int y = cy + top, h = ch - top;
		if (Pages.waiting(g, cx, y, cw, h)) return;
		boolean shut = Live.state.desk().isEmpty() && !closed();
		Theme.textRight(g, shut ? "Closed: its desk is gone" : Live.ledger.count() + " of " + Pages.all() + " exhibits", px + pw - 14, py + 15, 150, shut ? Theme.AMBER : Theme.DIM);
		if (tab == 0 && closed()) Pages.house(g, cx, y + 6, cw, "The town has no museum yet", "Build a house for it and put a museum desk inside. Then every first thing on a stand brings money: a pedestal, a glass case or a frame.");
		if (tab == 1) Pages.milestones(g, cx, y, cw, h);
		if (tab == 2) {
			long open = Live.state.digs().stream().filter(d -> d.finder().isEmpty()).count();
			Theme.text(g, open == 0 ? "No treasure is in the ground right now." : open == 1 ? "One treasure is still in the ground." : open + " treasures are still in the ground.", cx, y + 1, cw, open == 0 ? Theme.FAINT : Theme.AMBER);
		}
	}
}
