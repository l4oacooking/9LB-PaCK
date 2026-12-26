package dev.season.client.museum;

import dev.season.api.Apps;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.museum.MuseumNet;
import dev.season.museum.TreasureEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The owner's menu at their own buried chest: leave it where it is or take it back. */
final class BuriedScreen extends PanelScreen implements Watching {
	private final BlockPos pos;
	private boolean told, sure;

	BuriedScreen(BlockPos pos) { super("My buried treasure", 262, 134); this.pos = pos; }

	// The server only tells the name of the hunt to whoever looks at the museum.
	@Override public void added() { super.added(); if (!told) { told = true; ClientNet.send(new Apps.Looking(MuseumNet.APP)); } }
	@Override public void removed() { super.removed(); told = false; ClientNet.send(new Apps.Looking("")); }
	@Override public void changed() {}

	private TreasureEntity chest() { return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof TreasureEntity be && be.hunt() > 0 ? be : null; }

	@Override public void tick() {
		super.tick();
		if (chest() == null || !minecraft.player.isAlive() || !minecraft.player.isWithinBlockInteractionRange(pos, 4)) onClose();
	}

	@Override protected void build() {
		int y = cy + ch - 20, w = (cw - 6) / 2;
		if (!sure) { button(cx, y, w, 20, "Take it back", () -> { sure = true; refresh(); }); mainButton(cx + w + 6, y, w, 20, "Leave it here", this::onClose); }
		else { dangerButton(cx, y, w, 20, "Yes, open it", () -> Live.send(new MuseumNet.Do(MuseumNet.Act.TAKE_BACK, pos))); button(cx + w + 6, y, w, 20, "No", () -> { sure = false; refresh(); }); }
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		TreasureEntity be = chest();
		if (be == null) return;
		Live.picture(g, "chest_shut", cx, cy + 2, 48, 48);
		int x = cx + 58, w = cw - 58;
		MuseumNet.Dig dig = Live.state == null ? null : Live.state.digs().stream().filter(d -> d.id() == be.hunt()).findFirst().orElse(null);
		Theme.text(g, dig == null ? "Locked" : dig.title(), x, cy + 3, w, Theme.TEXT);
		if (dig != null) Theme.text(g, "Hidden on day " + dig.day(), x, cy + 14, w, Theme.FAINT);
		Theme.paragraph(g, sure ? "Then its map leads nowhere any more. Whoever has looked at the map is told." : "Whoever stands here with its map in the bag can open it, and what is inside belongs to them.", x, cy + 28, w, sure ? Theme.AMBER : Theme.DIM);
	}
}
