package dev.season.client.jobs;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.jobs.JobsNet;
import dev.season.jobs.PosterBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** The menu of a hanging poster: large on the left, on the right who is on it. */
class PosterScreen extends PanelScreen {
	private final BlockPos pos;
	private Rows<Optional<JobsNet.Wanted>> list;

	PosterScreen(BlockPos pos) { super("Wanted poster", 316, 216); this.pos = pos; }

	PosterBlockEntity poster() { return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof PosterBlockEntity be ? be : null; }

	@Override public void tick() {
		super.tick();
		if (poster() == null || minecraft.player == null || !minecraft.player.isWithinBlockInteractionRange(pos, 4)) onClose();
	}

	private int left() { return Posters.width(ch) + 12; }

	@Override protected void build() {
		int x = cx + left(), w = cw - left();
		list = rows(x, cy + 14, w, ch - 14 - 23, 24, this::row, c -> ClientNet.send(new JobsNet.PinPoster(pos, c.map(JobsNet.Wanted::who))));
		mainButton(x, cy + ch - 19, w, 19, "Put money on a head", () -> minecraft.setScreen(BountiesScreen.choose()));
	}

	private void row(GuiGraphics g, Optional<JobsNet.Wanted> c, int x, int y, int w, int h, boolean hot) {
		PosterBlockEntity be = poster();
		boolean on = be != null && be.pinned().equals(c.map(JobsNet.Wanted::who));
		if (on) Theme.outline(g, x, y, w, h, Theme.BRASS, Theme.BRASS, Theme.BRASS);
		if (c.isEmpty()) {
			Theme.text(g, "The most wanted", x + 7, y + 4, w - 12, Theme.TEXT);
			Theme.text(g, "changes by itself", x + 7, y + 13, w - 12, Theme.DIM);
			return;
		}
		Faces.draw(g, c.get().who(), x + 5, y + 4, 16, -1);
		Theme.text(g, c.get().name(), x + 27, y + 4, w - 32, Theme.TEXT);
		Theme.text(g, Money.text(c.get().sum()), x + 27, y + 13, w - 32, Theme.GREEN);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		List<Optional<JobsNet.Wanted>> all = new ArrayList<>();
		all.add(Optional.empty());
		JobsClient.heads.wanted().forEach(w -> all.add(Optional.of(w)));
		list.set(all);
		PosterBlockEntity be = poster();
		if (be != null) Posters.draw(g, be.face(), cx, cy, ch);
		Theme.text(g, "Who is on it?", cx + left() + 1, cy + 1, cw - left(), Theme.DIM);
	}
}
