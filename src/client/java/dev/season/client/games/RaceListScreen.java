package dev.season.client.games;

import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.games.GamesNet.Goal;
import dev.season.games.GamesNet.Race;
import dev.season.games.GamesNet.Rival;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** The list of the item race on a clipboard: what to find, how to get it, and how far the others are. */
final class RaceListScreen extends ClipScreen {
	private static final Identifier STAMP = Season.id("textures/gui/games/stamp.png");

	RaceListScreen() { super("Five things", 272, 236); }

	@Override void changed() { if (GamesClient.race.goals().isEmpty()) onClose(); }

	@Override protected void build() {}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Race race = GamesClient.race;
		List<Goal> goals = race.goals();
		if (goals.isEmpty()) return;
		int across = race.rivals().size() > 6 ? 3 : 2, lines = Math.min((race.rivals().size() + across - 1) / across, 3), foot = lines * 12 + 6, row = Math.min(33, (ch - foot) / goals.size());
		for (int i = 0; i < goals.size(); i++) {
			Goal goal = goals.get(i);
			int y = cy + i * row, mid = y + row / 2;
			// A pencil box, the picture, the name and how to get it.
			box(g, cx, mid - 6);
			g.renderFakeItem(goal.picture(), cx + 18, mid - 8);
			int x = cx + 40, w = cw - 40 - (goal.found() ? 30 : 0);
			List<FormattedCharSequence> hint = font.split(FormattedText.of(goal.hint()), w);
			int show = Math.min(hint.size(), row >= 30 ? 2 : row >= 20 ? 1 : 0), ty = mid - (9 + show * 9) / 2;
			Theme.text(g, goal.title(), x, ty, w, goal.found() ? Theme.INK_SOFT : Theme.INK);
			if (show == 1 && hint.size() > 1) Theme.text(g, goal.hint(), x, ty + 10, w, Theme.INK_SOFT);
			else for (int n = 0; n < show; n++) g.drawString(font, hint.get(n), x, ty + 10 + n * 9, Theme.INK_SOFT, false);
			if (goal.found()) { tick(g, cx, mid - 6, GREEN_INK); g.blit(RenderPipelines.GUI_TEXTURED, STAMP, cx + cw - 28, mid - 14, 0, 0, 28, 28, 28, 28); }
			if (i > 0) for (int d = cx; d < cx + cw; d += 4) g.fill(d, y, d + 2, y + 1, 0x406e5334);
		}
		int fy = cy + ch - foot + 4, half = cw / across;
		g.fill(cx, fy - 3, cx + cw, fy - 2, 0x806e5334);
		for (int i = 0; i < Math.min(race.rivals().size(), lines * across); i++) {
			Rival r = race.rivals().get(i);
			int x = cx + i % across * half, y = fy + i / across * 12, dots = goals.size() * 6;
			int ink = r.you() ? RED_INK : Theme.INK;
			// Three beside each other leave no room for names and boxes.
			if (across > 2) { int right = Theme.textRight(g, r.found() + "/" + goals.size(), x + half - 8, y + 1, 30, r.found() > 0 ? GREEN_INK : Theme.INK_SOFT); Theme.text(g, (i + 1) + ". " + (r.you() ? "You" : r.name()), x, y + 1, half - right - 12, ink); continue; }
			Theme.text(g, (i + 1) + ". " + (r.you() ? "You" : r.name()), x, y + 1, half - dots - 10, ink);
			boxes(g, x + half - dots - 6, y + 2, goals.size(), r.found());
		}
	}

	private static void box(GuiGraphics g, int x, int y) { Theme.outline(g, x, y, 12, 12, Theme.INK_SOFT, Theme.INK_SOFT, Theme.INK_SOFT); g.fill(x + 1, y + 1, x + 11, y + 11, 0xfff3ead0); }
}
