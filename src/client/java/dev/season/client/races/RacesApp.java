package dev.season.client.races;

import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.races.Races;
import dev.season.races.RacesNet;
import dev.season.races.RacesNet.Card;
import dev.season.races.RacesNet.Do;
import dev.season.races.Time;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** The app: all tracks with their best times, and how to build one. */
final class RacesApp extends AppScreen {
	private record Step(ItemLike picture, String text) {}
	private static final List<Step> HOW = List.of(
		new Step(Races.START, "Put down a start plate. Its arrows point where you look."),
		new Step(Races.BOOK, "Right-click it with a track book. Now the book knows the track."),
		new Step(Races.CHECKPOINT, "Put checkpoints on your way, with the book in your other hand. They get numbers."),
		new Step(Races.FINISH, "End with a finish plate. Without one the start is the finish."),
		new Step(Races.BOARD, "A board near the start shows the best times."),
		new Step(Races.BOOK, "Use the book in the air for name, laps, boats and entry. Then open the track."));

	private int tab;
	private Rows<Card> list;

	RacesApp() { super("races", "Races"); }

	void changed() { if (list != null) fill(); }

	private void fill() {
		list.empty = !RacesClient.known ? "One moment" : tab == 0 ? "There is no open track yet. Build the first one, \"How to\" shows the way." : "You have no track yet. Start with a start plate and a track book.";
		list.set(RacesClient.cards.stream().filter(c -> tab == 0 ? c.free() : c.mine()).toList());
	}

	@Override protected void build() {
		int top = cy + tabs(tab, n -> { tab = n; refresh(); }, "Open", "Mine", "How to");
		list = null;
		if (tab == 2) {
			rows(cx, top, cw, cy + ch - top, 34, (GuiGraphics g, Step step, int x, int y, int w, int h, boolean hot) -> {
				g.renderItem(new ItemStack(step.picture), x + 6, y + 9);
				int lines = Theme.font().split(FormattedText.of(step.text), w - 34).size();
				Theme.paragraph(g, step.text, x + 29, y + 1 + (h - Math.min(3, lines) * 10) / 2, w - 34, Theme.TEXT);
			}, null).set(HOW);
			return;
		}
		list = rows(cx, top, cw, cy + ch - top, 38, this::card, c -> ClientNet.send(new RacesNet.Act(Do.LOOK, c.track(), 0)));
		fill();
	}

	private void card(GuiGraphics g, Card c, int x, int y, int w, int h, boolean hot) {
		RacesClient.picture(g, c.boats() ? "boat" : "feet", x + 5, y + 5, 16, 16);
		int right = x + w - 6;
		String best = c.firstTicks() == 0 ? "No time yet" : Time.text(c.firstTicks());
		int bw = Theme.textRight(g, best, right, y + 5, 60, c.firstTicks() == 0 ? Theme.FAINT : Theme.BRASS_LIGHT);
		Theme.text(g, c.name(), x + 26, y + 5, w - 36 - bw, Theme.TEXT);
		int fw = Theme.textRight(g, c.firstTicks() == 0 ? "" : c.first(), right, y + 16, 60, Theme.DIM);
		Theme.text(g, tab == 1 && !c.free() ? "Closed" : "by " + c.builder(), x + 26, y + 16, w - 36 - fw, tab == 1 && !c.free() ? Theme.AMBER : Theme.DIM);
		String money = c.pot() > 0 ? "Jackpot " + Money.text(c.pot()) : c.fee() > 0 ? "Entry " + Money.text(c.fee()) : "Free";
		int mw = Theme.textRight(g, money, right, y + 27, 80, c.pot() > 0 ? Theme.GREEN : Theme.DIM);
		String where = c.sameWorld() ? c.at().getX() + ", " + c.at().getZ() : "In the " + c.world().replace("the_", "").replace('_', ' ');
		Theme.text(g, c.length() * Math.max(1, c.laps()) + " m  " + where, x + 6, y + 27, w - 16 - mw, Theme.FAINT);
	}

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {}
}
