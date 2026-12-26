package dev.season.client.games;

import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.games.GamesNet.Card;
import dev.season.games.GamesNet.Face;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The card that says who you are. It is drawn like from a deck: it turns faster, then slower, and stops with your picture up. */
final class RoleCard {
	private static final int W = 72, H = 104, TURNS = 6;
	private static final long COMES = 260, STAYS = 4200, GOES = 320;
	private static final Identifier BACK = Season.id("textures/gui/games/card_back.png");
	private static final Identifier[] FACES = Arrays.stream(Face.values()).map(f -> Season.id("textures/gui/games/card_" + f.name().toLowerCase(Locale.ROOT) + ".png")).toArray(Identifier[]::new);
	private static Card card;
	private static long since;
	private static int turned;

	private RoleCard() {}

	static void show(Card c) {
		if (c.face() < 0 || c.face() >= FACES.length) return;
		card = c;
		since = Util.getMillis();
		turned = 0;
		sound(SoundEvents.BOOK_PAGE_TURN, 1);
	}
	static void off() { card = null; }
	static boolean shown() { return card != null; }
	private static void sound(SoundEvent s, float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, 1)); }

	/** How long the turning takes. Without the shuffling it only turns once. */
	private static long turning() { return card.quick() ? 420 : 2100; }

	static void draw(GuiGraphics g) {
		if (card == null) return;
		long t = Util.getMillis() - since, end = COMES + turning() + STAYS;
		if (t > end + GOES) { card = null; return; }
		// Half turns made so far: the back is up at even numbers. It ends on an odd one, with your picture.
		int all = card.quick() ? 1 : TURNS * 2 + 1;
		double k = Mth.clamp((t - COMES) / (double) turning(), 0, 1), half = all * (1 - Math.pow(1 - k, 2.4));
		if (k >= 1) half = all;
		int now = (int) (half + .5);
		if (now != turned) { turned = now; if (now % 2 == 1) sound(now == all ? SoundEvents.UI_TOAST_IN : SoundEvents.BOOK_PAGE_TURN, now == all ? 1 : 1.2f + now * .03f); }
		double wide = Math.abs(Math.cos(half * Math.PI));
		// In between other pictures flash by, the last one is the real one.
		Identifier side = now % 2 == 0 ? BACK : FACES[now == all ? card.face() : (card.face() + (all - now) / 2) % FACES.length];

		double in = Mth.clamp(t / (double) COMES, 0, 1), out = Mth.clamp((t - end) / (double) GOES, 0, 1);
		List<FormattedCharSequence> line = Theme.font().split(FormattedText.of(card.line()), Math.min(230, g.guiWidth() - 24));
		int block = H + 26 + line.size() * 10, top = Math.max(4, (g.guiHeight() - block) / 2 - 6), midX = g.guiWidth() / 2;
		double y = top + (1 - Math.pow(1 - in, 3)) * 40 - 40 - out * out * (top + H + 20);
		boolean known = now == all;

		// A soft light behind the card once it is known.
		if (known && out == 0) { double glow = Math.min(1, (half - all + .5) * 2) * (.75 + .25 * Math.sin(t / 260.0)); for (int i = 1; i <= 5; i++) Theme.chip(g, midX - W / 2 - i * 2, (int) y - i * 2, W + i * 4, H + i * 4, ((int) (glow * 26) << 24) | 0xffc860); }
		g.pose().pushMatrix();
		g.pose().translate(midX, (float) y);
		g.pose().scale((float) Math.max(.03, wide), 1);
		g.fill(-W / 2 + 3, 5, W / 2 + 3, H + 4, 0x60000000);
		int shade = (int) (255 * (.55 + .45 * wide));
		g.blit(RenderPipelines.GUI_TEXTURED, side, -W / 2, 0, 0, 0, W, H, W, H, 0xff000000 | shade << 16 | shade << 8 | shade);
		g.pose().popMatrix();

		if (!known || out > 0) return;
		int w = Math.max((int) (Theme.font().width(card.title()) * 1.5), line.stream().mapToInt(Theme.font()::width).max().orElse(0)) + 18, ty = top + H + 5;
		w = Math.min(w, g.guiWidth() - 8);
		Theme.chip(g, midX - w / 2 - 1, ty - 1, w + 2, 21 + line.size() * 10, Theme.BRASS_DARK);
		Theme.chip(g, midX - w / 2, ty, w, 19 + line.size() * 10, 0xf0170f0a);
		float scale = Math.min(1.5f, (w - 12f) / Theme.font().width(card.title()));
		Theme.big(g, card.title(), (int) (midX - Theme.font().width(card.title()) * scale / 2), ty + 4, scale, Theme.BRASS_LIGHT);
		for (int i = 0; i < line.size(); i++) g.drawString(Theme.font(), line.get(i), midX - Theme.font().width(line.get(i)) / 2, ty + 18 + i * 10, Theme.TEXT, false);
	}
}
