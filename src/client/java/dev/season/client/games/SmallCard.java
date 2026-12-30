package dev.season.client.games;

import dev.season.client.ui.Theme;
import dev.season.games.BingoCard;
import dev.season.games.GamesNet.Sheet;
import dev.season.games.GamesNet.Square;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

/** The bingo card in the corner at the bottom right, small enough to be in nobody's way, and above it for some seconds what the others have got. */
final class SmallCard {
	/** The switch on the large card. */
	static boolean on = true;
	private static final long SHOWN = 6000, FLASH = 1500;
	private record Line(String text, int colour, int square, long at) {}
	private static final List<Line> LINES = new ArrayList<>();

	private SmallCard() {}

	/** Compares what the server says now with what it said before. */
	static void news(Sheet before, Sheet now) {
		if (before.squares().size() != now.squares().size()) { LINES.clear(); return; }
		for (int i = 0; i < now.squares().size(); i++) {
			long got = now.squares().get(i).had() & ~before.squares().get(i).had();
			for (int s = 0; s < now.sides().size(); s++) if ((got >> s & 1) != 0) LINES.add(new Line(s == now.mine() ? "" : now.sides().get(s).name() + ": " + now.squares().get(i).title(), now.sides().get(s).colour(), i, Util.getMillis()));
		}
	}

	static void draw(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		Sheet card = GamesClient.bingo;
		if (card.squares().size() < BingoCard.SIZE || mc.options.hideGui || mc.player == null || mc.getDebugOverlay().showDebugScreen() || mc.screen instanceof BingoScreen) return;
		long time = Util.getMillis();
		LINES.removeIf(l -> time - l.at > SHOWN);
		// One pixel of a picture is a whole number of pixels on the screen, or it looks torn.
		int gui = Math.max(1, mc.getWindow().getGuiScale()), pixel = Math.max(1, Math.round(gui * .6f));
		float scale = pixel / (float) gui;
		int cell = (int) Math.ceil(16 * scale) + 3, size = 5 * cell + 5, x = g.guiWidth() - size - 4, y = g.guiHeight() - size - 4;
		// Not over the hotbar with the phone beside it, and not over the board at the side.
		boolean fits = on && x > g.guiWidth() / 2 + 120 && y > g.guiHeight() / 2 + 40;
		if (fits) {
			Theme.chip(g, x, y, size, size, 0xd086662a);
			Theme.chip(g, x + 1, y + 1, size - 2, size - 2, 0xd817110d);
			int wanted = BingoScreen.wanted(card, card.mine());
			for (int i = 0; i < BingoCard.SIZE; i++) square(g, card, i, x + 3 + i % 5 * cell, y + 3 + i / 5 * cell, cell - 1, scale, (wanted >> i & 1) != 0, time);
		} else y = g.guiHeight() - 40;
		int n = 0;
		for (int i = LINES.size() - 1; i >= 0 && n < 3; i--) {
			Line l = LINES.get(i);
			if (l.text.isEmpty()) continue;
			int w = Math.min(Theme.font().width(l.text), g.guiWidth() / 3) + 11, ly = y - 13 - n++ * 12;
			float seen = Math.clamp((SHOWN - (time - l.at)) / 400f, .05f, 1);
			Theme.chip(g, g.guiWidth() - w - 4, ly, w, 11, Math.round(0xc0 * seen) << 24 | 0x17110d);
			g.fill(g.guiWidth() - w - 2, ly + 2, g.guiWidth() - w, ly + 9, Math.round(255 * seen) << 24 | l.colour & 0xffffff);
			Theme.text(g, l.text, g.guiWidth() - w + 3, ly + 2, w - 9, Math.round(255 * seen) << 24 | Theme.TEXT & 0xffffff);
		}
	}

	private static void square(GuiGraphics g, Sheet card, int i, int x, int y, int size, float scale, boolean wanted, long time) {
		Square q = card.squares().get(i);
		boolean mine = card.mine() >= 0 && (q.had() >> card.mine() & 1) != 0, closed = card.lockout() && q.had() != 0 && !mine;
		int back = mine ? BingoScreen.mix(Theme.SCREEN, card.sides().get(card.mine()).colour(), .85) : closed ? BingoScreen.mix(Theme.SCREEN, card.sides().get(BingoScreen.owner(q)).colour(), .7) : 0xff33261b;
		for (Line l : LINES) if (l.square == i && time - l.at < FLASH) back = BingoScreen.mix(back, 0xfff6ead0, .8 * (1 - (time - l.at) / (double) FLASH));
		g.fill(x, y, x + size, y + size, back);
		g.pose().pushMatrix();
		g.pose().translate(x + (size - 16 * scale) / 2, y + (size - 16 * scale) / 2);
		g.pose().scale(scale, scale);
		g.renderFakeItem(q.picture(), 0, 0);
		g.pose().popMatrix();
		if (closed) g.fill(x, y, x + size, y + size, 0xa0000000 | back & 0xffffff);
		if (wanted && time / 400 % 2 == 0) Theme.outline(g, x - 1, y - 1, size + 2, size + 2, Theme.AMBER, Theme.AMBER, Theme.AMBER);
		if (card.lockout()) return;
		int others = 0;
		for (int s = 0; s < card.sides().size() && others * 3 + 2 <= size; s++) if (s != card.mine() && (q.had() >> s & 1) != 0) { int dx = x + others++ * 3; g.fill(dx, y + size - 2, dx + 2, y + size, 0xff000000 | card.sides().get(s).colour()); }
	}
}
