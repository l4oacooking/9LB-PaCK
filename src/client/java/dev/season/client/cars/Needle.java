package dev.season.client.cars;

import dev.season.cars.Car;
import dev.season.cars.Drive;
import dev.season.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

/** How fast, in which gear, and how fast the engine turns; and for the first seconds what is on which key. */
final class Needle {
	private static final int W = 96, H = 34, HELP = 11_000;

	private Needle() {}

	static void draw(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		Car c = Wheel.driven();
		if (c == null || mc.options.hideGui) return;
		Drive d = c.drive();
		int x = g.guiWidth() - W - 6, y = g.guiHeight() - H - 6;
		Theme.chip(g, x, y, W, H, Theme.BRASS_DARK);
		Theme.chip(g, x + 1, y + 1, W - 2, H - 2, Theme.SCREEN);
		String fast = "" + Math.round(Math.abs(d.ahead) * 3.6);
		Theme.big(g, fast, x + 46 - Theme.font().width(fast) * 2, y + 6, 2, Theme.TEXT);
		Theme.text(g, "km/h", x + 50, y + 13, 26, Theme.DIM);
		String gear = c.model().gears == 0 ? d.ahead < -.3 ? "R" : "D" : d.gear < 0 ? "R" : d.gear == 0 ? "N" : "" + d.gear;
		Theme.textCenter(g, gear, x + W - 11, y + 8, 14, Theme.AMBER);
		double revs = d.revs();
		Theme.bar(g, x + 6, y + H - 8, W - 12, 3, Math.min(1, revs), revs > .92 ? Theme.RED : Theme.BRASS);
		if ((c.doing & Car.LIGHTS) != 0) g.fill(x + W - 13, y + 20, x + W - 8, y + 22, Theme.BLUE);
		long t = Util.getMillis() - Wheel.since;
		if (t > HELP) return;
		Options o = mc.options;
		String[] lines = c.model().gears > 0
			? new String[] { key(o.keyUse) + ": next gear", key(o.keyAttack) + ": gear down, below N is R", key(o.keyJump) + ": handbrake, drift", key(o.keySwapOffhand) + ": lights", key(o.keyPickItem) + ": horn", key(o.keyShift) + ": get out" }
			: new String[] { key(o.keyJump) + ": handbrake, drift", key(o.keySwapOffhand) + ": lights", key(o.keyAttack) + ": horn", key(o.keyShift) + ": get out" };
		int w = 0;
		for (String s : lines) w = Math.max(w, Theme.font().width(s));
		w += 12;
		int h = lines.length * 11 + 7, hx = g.guiWidth() - w - 6, hy = y - h - 4;
		Theme.chip(g, hx, hy, w, h, 0xd017110d);
		for (int i = 0; i < lines.length; i++) Theme.text(g, lines[i], hx + 6, hy + 5 + i * 11, w - 8, Theme.TEXT);
	}

	private static String key(net.minecraft.client.KeyMapping k) { return k.getTranslatedKeyMessage().getString(); }
}
