package dev.season.client.museum;

import dev.season.api.Apps;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.museum.Halls;
import dev.season.museum.Museum;
import dev.season.museum.MuseumNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The big book on the museum's desk. At a desk that is not the museum it only offers to move here. */
final class DeskScreen extends PanelScreen implements Watching {
	private static int tab;
	private final BlockPos pos;
	private Rows<?> list;
	private int top;
	private boolean told, sure;

	DeskScreen(BlockPos pos) { super("Museum", 380, 236); this.pos = pos; }

	// The server sends the state to whoever looks at the app; the desk shows the same.
	@Override public void added() { super.added(); if (!told) { told = true; ClientNet.send(new Apps.Looking(MuseumNet.APP)); } }
	@Override public void removed() { super.removed(); told = false; ClientNet.send(new Apps.Looking("")); }
	@Override public void changed() { double at = list == null ? 0 : list.scroll(); refresh(); if (list != null) list.scroll(at); }

	private boolean here() { return Live.state.desk().filter(d -> d.pos().equals(pos) && d.dimension() == minecraft.level.dimension()).isPresent(); }

	@Override public void tick() {
		super.tick();
		if (!minecraft.level.getBlockState(pos).is(Museum.DESK) || !minecraft.player.isAlive() || !minecraft.player.isWithinBlockInteractionRange(pos, 4)) onClose();
	}

	@Override protected void build() {
		list = null;
		top = 0;
		if (Live.state == null) return;
		if (!here()) {
			int w = Math.min(170, cw), x = cx + (cw - w) / 2, y = cy + ch - 24;
			if (Live.state.desk().isEmpty()) mainButton(x, y, w, 20, "Open the museum here", this::move);
			else if (!sure) mainButton(x, y, w, 20, "Move the museum here", () -> { sure = true; refresh(); });
			else { mainButton(x, y, w - 52, 20, "Yes, move it", this::move); button(x + w - 50, y, 50, 20, "No", () -> { sure = false; refresh(); }); }
			return;
		}
		top = tabs(tab, i -> { tab = i; list = null; refresh(); }, "Collection", "Finders", "This house");
		int y = cy + top, h = ch - top;
		if (tab == 0) addRenderableWidget(new Gallery(cx, y, cw, h));
		if (tab == 1) list = addRenderableWidget(Pages.finders(cx, y, cw, h));
		if (tab == 2) list = addRenderableWidget(Pages.latest(cx, y + 14, half(), h - 14));
	}
	private int half() { return cw * 50 / 100; }

	private void move() { sure = false; Live.send(new MuseumNet.Do(MuseumNet.Act.MOVE, pos)); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int y = cy + top, h = ch - top;
		if (Pages.waiting(g, cx, y, cw, h)) return;
		Theme.textRight(g, Live.ledger.count() + " of " + Pages.all() + " exhibits", px + pw - 14, py + 12, 130, Theme.DIM);
		if (!here()) {
			boolean none = Live.state.desk().isEmpty();
			Pages.house(g, cx, y + 4, cw, none ? "The museum has no house" : "The museum is somewhere else", none ? "Open it here. Stands within " + Halls.REACH + " blocks of this desk belong to it." : "It can move here. Everything in its book stays, but only stands within " + Halls.REACH + " blocks of this desk belong to it then.");
			return;
		}
		if (tab == 1) Pages.milestones(g, cx, y, cw, h);
		if (tab == 2) {
			Theme.text(g, "Latest finds", cx, y + 2, half(), Theme.BRASS_LIGHT);
			int x = cx + half() + 10, w = cw - half() - 10;
			Theme.text(g, "Right now", x, y + 2, w, Theme.BRASS_LIGHT);
			int ty = y + 16;
			ty += Theme.paragraph(g, Live.state.stands() == 1 ? "One exhibit stands here." : Live.state.stands() + " exhibits stand here.", x, ty, w, Theme.TEXT) + 6;
			ty += Theme.paragraph(g, "Everything on a pedestal, in a glass case or in a frame within " + Halls.REACH + " blocks of this desk belongs to the museum.", x, ty, w, Theme.DIM) + 6;
			ty += Theme.paragraph(g, "The first one of a kind in this world is paid once. You can take your things home again, the plate stays.", x, ty, w, Theme.DIM) + 6;
			if (ty + 20 < cy + ch) Theme.paragraph(g, "Right-click a stand with something in your hand.", x, ty, w, Theme.FAINT);
		}
	}
}
