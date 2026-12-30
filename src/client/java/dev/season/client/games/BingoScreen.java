package dev.season.client.games;

import dev.season.client.ui.Theme;
import dev.season.games.BingoCard;
import dev.season.games.GamesNet.Sheet;
import dev.season.games.GamesNet.Side;
import dev.season.games.GamesNet.Square;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/** The bingo card on a clipboard: 25 pictures, who has what, and below it how to get the one under the mouse. */
final class BingoScreen extends ClipScreen {
	/** The lines at the bottom that explain one square. */
	private static final int ABOUT = 33, GAP = 10;

	BingoScreen() { super("Bingo", 316, 238); }

	@Override void changed() { if (GamesClient.bingo.squares().isEmpty()) onClose(); }

	@Override protected void build() {
		int x = cx + 5 * cell() + GAP;
		button(x, cy + 5 * cell() - 14, cx + cw - x, 14, SmallCard.on ? "Small card: on" : "Small card: off", () -> { SmallCard.on = !SmallCard.on; refresh(); });
	}

	private int cell() { return Math.min((ch - ABOUT) / 5, (cw - GAP - 92) / 5); }

	/** Which squares a side has, one bit for each. */
	static int had(Sheet card, int side) {
		int bits = 0;
		if (side >= 0) for (int i = 0; i < card.squares().size(); i++) if ((card.squares().get(i).had() >> side & 1) != 0) bits |= 1 << i;
		return bits;
	}
	/** The squares that would fill a line for them. */
	static int wanted(Sheet card, int side) {
		int has = had(card, side), out = 0;
		if (!card.lockout()) for (int line : BingoCard.LINES) if (Integer.bitCount(line & has) == BingoCard.SIDE - 1) out |= line & ~has;
		return out;
	}
	static int mix(int a, int b, double t) {
		int out = 0xff;
		for (int s = 16; s >= 0; s -= 8) out = out << 8 | (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t);
		return out;
	}
	static int owner(Square q) { return q.had() == 0 ? -1 : Long.numberOfTrailingZeros(q.had()); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Sheet card = GamesClient.bingo;
		if (card.squares().size() < BingoCard.SIZE) return;
		int c = cell(), wanted = wanted(card, card.mine()), over = -1;
		for (int i = 0; i < BingoCard.SIZE; i++) {
			int x = cx + i % 5 * c, y = cy + i / 5 * c;
			boolean hot = mouseX >= x && mouseX < x + c && mouseY >= y && mouseY < y + c;
			if (hot) over = i;
			square(g, card, i, x, y, c - 2, hot, (wanted >> i & 1) != 0);
		}
		about(g, card, over, cy + 5 * c + 3);
		sides(g, card, cx + 5 * c + GAP, 5 * c - 18);
	}

	private static void square(GuiGraphics g, Sheet card, int i, int x, int y, int size, boolean hot, boolean wanted) {
		Square q = card.squares().get(i);
		boolean mine = card.mine() >= 0 && (q.had() >> card.mine() & 1) != 0, closed = card.lockout() && q.had() != 0 && !mine;
		int paper = hot ? 0xfffffbea : 0xfff3ead0;
		if (mine) paper = mix(paper, card.sides().get(card.mine()).colour(), .5); else if (closed) paper = mix(paper, card.sides().get(owner(q)).colour(), .5);
		int edge = wanted && Util.getMillis() / 400 % 2 == 0 ? Theme.AMBER : hot ? Theme.INK : Theme.INK_SOFT;
		g.fill(x, y, x + size, y + size, edge);
		g.fill(x + 1, y + 1, x + size - 1, y + size - 1, paper);
		if (wanted) Theme.outline(g, x + 1, y + 1, size - 2, size - 2, edge, edge, edge);
		int ix = x + (size - 16) / 2, iy = y + (size - 16) / 2 - (card.lockout() ? 0 : 1);
		g.renderFakeItem(q.picture(), ix, iy);
		if (closed) {
			// Theirs, and nothing anybody else can do about it.
			g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x58000000 | paper & 0xffffff);
			UUID face = card.sides().get(owner(q)).people().stream().findFirst().orElse(null);
			if (face != null) face(g, face, x + size - 11, y + size - 11, 9);
		}
		if (mine) tick(g, x + size - 14, y + 1, 0xff2f5a1c);
		if (card.lockout()) return;
		// A dot for everybody else who has it.
		int most = (size - 4) / 5, n = 0;
		for (int s = 0; s < card.sides().size() && n < most; s++) if (s != card.mine() && (q.had() >> s & 1) != 0) { int dx = x + 3 + n++ * 5; g.fill(dx - 1, y + size - 6, dx + 4, y + size - 1, 0xff3a2413); g.fill(dx, y + size - 5, dx + 3, y + size - 2, 0xff000000 | card.sides().get(s).colour()); }
	}

	private void about(GuiGraphics g, Sheet card, int i, int y) {
		g.fill(cx, y, cx + cw, y + 1, 0x806e5334);
		if (i < 0) { Theme.text(g, "Point at a square to see how to get it.", cx, y + 5, cw, Theme.INK_SOFT); return; }
		Square q = card.squares().get(i);
		List<String> who = IntStream.range(0, card.sides().size()).filter(s -> (q.had() >> s & 1) != 0).mapToObj(s -> name(card, s)).toList();
		int right = who.isEmpty() ? 0 : Theme.textRight(g, String.join(", ", who), cx + cw, y + 5, cw / 2, card.mine() >= 0 && (q.had() >> card.mine() & 1) != 0 ? GREEN_INK : RED_INK);
		Theme.text(g, q.title(), cx, y + 5, cw - right - 8, Theme.INK);
		List<FormattedCharSequence> hint = font.split(FormattedText.of(q.hint()), cw);
		for (int n = 0; n < Math.min(2, hint.size()); n++) g.drawString(font, hint.get(n), cx, y + 15 + n * 9, Theme.INK_SOFT, false);
	}
	private static String name(Sheet card, int side) { return side != card.mine() ? card.sides().get(side).name() : card.teams() ? "Your team" : "You"; }

	/** Everybody who is still here, the best first. */
	private void sides(GuiGraphics g, Sheet card, int x, int h) {
		int w = cx + cw - x, y = cy;
		Theme.text(g, card.lockout() ? "Lockout" : "Bingo", x, y, w, Theme.INK);
		y += 10 + Theme.paragraph(g, card.lockout() ? "Most squares win." : "Five in a row win.", x, y + 10, w, Theme.INK_SOFT) + 3;
		List<Integer> order = IntStream.range(0, card.sides().size()).filter(s -> !card.sides().get(s).people().isEmpty()).boxed()
			.sorted((a, b) -> { Side p = card.sides().get(a), q = card.sides().get(b); return card.lockout() || p.longest() == q.longest() ? q.squares() - p.squares() : q.longest() - p.longest(); }).toList();
		if (order.isEmpty()) return;
		int room = cy + h - y, row = Math.clamp(room / order.size(), 12, 25);
		for (int s : order) {
			if (y + row > cy + h + 2) return;
			Side side = card.sides().get(s);
			boolean mine = s == card.mine(), high = row >= 22;
			g.fill(x, y, x + 3, y + row - 2, 0xff000000 | side.colour());
			face(g, side.people().getFirst(), x + 5, y, 10);
			int squares = high ? 0 : Theme.textRight(g, Integer.toString(side.squares()), x + w, y + 1, 20, Theme.INK);
			Theme.text(g, name(card, s), x + 18, y + 1, w - 20 - squares, mine ? RED_INK : Theme.INK);
			if (high) {
				Theme.text(g, side.squares() + (side.squares() == 1 ? " square" : " squares"), x + 5, y + 12, w - (card.lockout() ? 6 : 38), Theme.INK_SOFT);
				if (!card.lockout()) boxes(g, x + w - 29, y + 13, BingoCard.SIDE, side.longest());
			}
			y += row;
		}
	}

	private static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		var server = Minecraft.getInstance().getConnection();
		PlayerInfo info = server == null ? null : server.getPlayerInfo(who);
		PlayerFaceRenderer.draw(g, info != null ? info.getSkin() : DefaultPlayerSkin.get(who), x, y, size);
	}
}
