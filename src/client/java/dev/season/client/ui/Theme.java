package dev.season.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/** The one look of every menu: walnut and brass outside, a warm dark screen with cream text inside. Draw with these, never with own colours for the same thing. */
public final class Theme {
	public static final int WALNUT = 0xff51351f, WALNUT_LIGHT = 0xff6b4427, WALNUT_DARK = 0xff24150b;
	public static final int BRASS = 0xffc9a24b, BRASS_LIGHT = 0xfff0d48a, BRASS_DARK = 0xff86662a;
	/** The screen, a card on it, a card under the mouse. */
	public static final int SCREEN = 0xff17110d, CARD = 0xff251b14, CARD_HOT = 0xff33261b, LINE = 0xff3d2e21;
	public static final int TEXT = 0xfff6ead0, DIM = 0xffb09b7c, FAINT = 0xff7a6850;
	/** Money coming in, money going out or danger, and what wants attention. */
	public static final int GREEN = 0xff8fc46a, RED = 0xffe0705a, AMBER = 0xffffb347, BLUE = 0xff86b6d9;
	public static final int PAPER = 0xffe6d9b8, PAPER_EDGE = 0xffc4b286, INK = 0xff3a2413, INK_SOFT = 0xff6e5334;

	private Theme() {}

	public static Font font() { return Minecraft.getInstance().font; }
	static boolean keyboard() { return Minecraft.getInstance().getLastInputType().isKeyboard(); }

	private static FormattedCharSequence order(String s) { return Language.getInstance().getVisualOrder(FormattedText.of(s)); }

	/** The text cut with dots if it is wider than {@code max}. Arabic is drawn the right way round. */
	public static FormattedCharSequence fit(String s, int max) {
		Font font = font();
		FormattedCharSequence all = order(s);
		if (font.width(all) <= max) return all;
		String cut = font.plainSubstrByWidth(s, Math.max(0, max - font.width("...")));
		while (true) {
			FormattedCharSequence out = order(cut.stripTrailing() + "...");
			if (cut.isEmpty() || font.width(out) <= max) return out;
			cut = cut.substring(0, cut.offsetByCodePoints(cut.length(), -1));
		}
	}

	/** Text on one line, cut to fit. Returns its width. */
	public static int text(GuiGraphics g, String s, int x, int y, int max, int color) {
		if (max < 6) return 0;
		FormattedCharSequence line = fit(s, max);
		g.drawString(font(), line, x, y, color, false);
		return font().width(line);
	}

	/** Ends at {@code right}. */
	public static int textRight(GuiGraphics g, String s, int right, int y, int max, int color) {
		FormattedCharSequence line = fit(s, max);
		int w = font().width(line);
		g.drawString(font(), line, right - w, y, color, false);
		return w;
	}

	public static void textCenter(GuiGraphics g, String s, int middle, int y, int max, int color) {
		FormattedCharSequence line = fit(s, max);
		g.drawString(font(), line, middle - font().width(line) / 2, y, color, false);
	}

	/** Text over several lines. Returns the height it took. */
	public static int paragraph(GuiGraphics g, String s, int x, int y, int w, int color) {
		int from = y;
		for (FormattedCharSequence line : font().split(FormattedText.of(s), w)) { g.drawString(font(), line, x, y, color, false); y += 10; }
		return y - from;
	}

	/** Bigger text, for balances and prices. {@code scale} 2 = double. */
	public static void big(GuiGraphics g, String s, int x, int y, float scale, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.drawString(font(), order(s), 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** A filled box with its corner pixels cut off. */
	public static void chip(GuiGraphics g, int x, int y, int w, int h, int color) {
		g.fill(x + 1, y, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	public static void outline(GuiGraphics g, int x, int y, int w, int h, int top, int side, int bottom) {
		g.fill(x + 1, y, x + w - 1, y + 1, top);
		g.fill(x, y + 1, x + 1, y + h - 1, side);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, side);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, bottom);
	}

	/** A card on the screen, for a row or a group of things. */
	public static void card(GuiGraphics g, int x, int y, int w, int h, boolean hot) {
		chip(g, x, y, w, h, hot ? CARD_HOT : CARD);
		g.fill(x + 1, y, x + w - 1, y + 1, hot ? BRASS_DARK : LINE);
	}

	/** A walnut body with a brass rim around a dark screen. The screen is {@code edge} pixels smaller on every side. */
	public static void body(GuiGraphics g, int x, int y, int w, int h, int edge) {
		g.fill(x + 3, y + 4, x + w + 2, y + h + 3, 0x70000000);
		chip(g, x, y + 1, w, h - 2, WALNUT_DARK);
		g.fill(x + 2, y, x + w - 2, y + h, WALNUT_DARK);
		chip(g, x + 1, y + 1, w - 2, h - 2, WALNUT);
		for (int row = 3; row < h - 3; row += 2) {
			int seed = row * 0x9e3779b1 ^ row >>> 3;
			seed ^= seed >>> 15;
			int from = Math.floorMod(seed, Math.max(1, w - 8)), length = 30 + Math.floorMod(seed >> 8, w / 2);
			g.fill(x + 3 + from, y + row, Math.min(x + w - 3, x + 3 + from + length), y + row + 1, (seed & 64) == 0 ? 0x506b4427 : 0x40301b0d);
		}
		g.fill(x + 3, y + 1, x + w - 3, y + 2, 0xff8a5c36);
		int e = edge - 1;
		outline(g, x + e, y + e, w - e * 2, h - e * 2, BRASS_LIGHT, BRASS, BRASS_DARK);
		g.fill(x + edge, y + edge, x + w - edge, y + h - edge, SCREEN);
		g.fill(x + edge, y + edge, x + w - edge, y + edge + 1, 0x60000000);
	}

	public static void paper(GuiGraphics g, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, PAPER);
		g.fill(x, y, x + w, y + 1, 0xfff3ead0);
		g.fill(x, y + h - 1, x + w, y + h, PAPER_EDGE);
		g.fill(x + w - 1, y + 1, x + w, y + h, PAPER_EDGE);
	}

	/** A bar from 0 to 1. */
	public static void bar(GuiGraphics g, int x, int y, int w, int h, double full, int color) {
		g.fill(x, y, x + w, y + h, 0xff0d0906);
		g.fill(x, y, x + (int) Math.round(w * Math.clamp(full, 0, 1)), y + h, color);
	}
}
