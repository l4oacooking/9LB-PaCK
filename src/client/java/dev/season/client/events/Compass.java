package dev.season.client.events;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.client.ui.Theme;
import dev.season.client.ui.TopEdge;
import dev.season.events.Bearing;
import dev.season.events.CartEntity;
import dev.season.events.CrateEntity;
import dev.season.events.Events;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.level.Level;

/** The strip at the top of the screen that shows the way to a surprise, and how far its lock is. */
final class Compass {
	private static final int W = 184, H = 17;
	/** Degrees to each side that fit on it. */
	private static final double WIDE = 80;

	private Compass() {}

	static void draw(GuiGraphics g, float partial) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		Events.Now now = Current.now;
		// A race or a tournament has the place at the top. Minecraft's own bars only push it down.
		if (p == null || Current.hidden || TopEdge.others() > 0 || !now.place() || mc.level.dimension() != Level.OVERWORLD || mc.getDebugOverlay().showDebugScreen()) return;
		int x = (g.guiWidth() - W) / 2, y = 4 + TopEdge.bars(), mid = x + W / 2;
		double yaw = p.getViewYRot(partial), px = p.getX(), pz = p.getZ(), tx = now.at().getX() + .5, tz = now.at().getZ() + .5;
		g.fill(x + 2, y + 2, x + W + 1, y + H + 2, 0x50000000);
		Theme.chip(g, x, y, W, H, Theme.WALNUT_DARK);
		Theme.chip(g, x + 1, y + 1, W - 2, H - 2, Theme.WALNUT);
		Theme.outline(g, x + 2, y + 2, W - 4, H - 4, Theme.BRASS_DARK, Theme.BRASS, Theme.BRASS_LIGHT);
		g.fill(x + 3, y + 3, x + W - 3, y + H - 3, 0xff1b130d);
		g.enableScissor(x + 3, y + 3, x + W - 3, y + H - 3);
		for (int a = 0; a < 360; a += 15) {
			double t = Bearing.wrap(a - yaw);
			if (Math.abs(t) > WIDE + 6) continue;
			int at = mid + (int) Math.round(t / WIDE * (W / 2 - 6)), dim = (int) (255 * Math.clamp(1.25 - Math.abs(t) / WIDE, 0, 1));
			if (a % 90 == 0) Theme.textCenter(g, new String[] {"S", "W", "N", "E"}[a / 90], at, y + 5, 12, dim << 24 | (a == 180 ? 0xffb347 : 0xf6ead0));
			else g.fill(at, y + (a % 45 == 0 ? 5 : 7), at + 1, y + H - (a % 45 == 0 ? 5 : 7), dim << 24 | 0xb09b7c);
		}
		g.disableScissor();
		double turn = Bearing.turn(px, pz, yaw, tx, tz), far = Math.hypot(tx - px, tz - pz), edge = Math.clamp(turn, -WIDE, WIDE);
		int at = mid + (int) Math.round(edge / WIDE * (W / 2 - 10));
		// The mark swings a little when the thing is behind the player, to say: turn around.
		if (Math.abs(turn) > WIDE) at += (int) Math.round(Math.sin(p.tickCount / 4.0) * 1.5);
		g.blit(RenderPipelines.GUI_TEXTURED, Season.id("textures/gui/events/mark_" + now.kind() + ".png"), at - 8, y, 0, 0, 16, 16, 16, 16);
		if (Math.abs(turn) > WIDE) Theme.text(g, turn < 0 ? "<" : ">", turn < 0 ? at - 13 : at + 9, y + 5, 8, Theme.AMBER);
		float falls = Current.falls(partial);
		String line = falls > 0 ? "It lands in " + Clock.text((long) falls + 19) : (now.exact() ? "" : "about ") + (now.exact() ? Math.round(far) : Math.round(far / 10) * 10) + " blocks,  " + Clock.text(Current.left()) + " left";
		if (far < 40 && Math.abs(now.at().getY() - p.getY()) > 6 && now.exact() && falls <= 0) line += now.at().getY() > p.getY() ? ",  above you" : ",  below you";
		g.drawString(mc.font, line, mid - mc.font.width(line) / 2, y + H + 3, Theme.TEXT, true);
		if (far < 14) near(g, mc, p, mid, y + H + 15);
	}

	/** Beside the thing itself: what to do, and how far it is. */
	private static void near(GuiGraphics g, Minecraft mc, LocalPlayer p, int mid, int y) {
		List<CrateEntity> crates = mc.level.getEntitiesOfClass(CrateEntity.class, p.getBoundingBox().inflate(10));
		if (!crates.isEmpty()) {
			CrateEntity c = crates.getFirst();
			if (c.open()) { panel(g, mid, y, "Open!", 1, Theme.GREEN); return; }
			if (c.rivals()) { panel(g, mid, y, "Two at one lock. It does not turn.", c.lock(), Theme.RED); return; }
			boolean beside = p.distanceTo(c) <= CrateEntity.BESIDE;
			panel(g, mid, y, beside ? "The lock opens in " + c.seconds() + " s. Stay here." : "Come closer to turn the lock", c.lock(), beside ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
			return;
		}
		List<CartEntity> carts = mc.level.getEntitiesOfClass(CartEntity.class, p.getBoundingBox().inflate(12));
		if (carts.isEmpty()) return;
		CartEntity c = carts.getFirst();
		if (c.open()) panel(g, mid, y, "Take the bags to a bank counter", 1, Theme.GREEN);
		else panel(g, mid, y, c.stopped() ? "Knock on it! " + c.knocks() + " of 3" : "Stand in its way", c.knocks() / 3f, c.stopped() ? Theme.BRASS_LIGHT : Theme.BRASS_DARK);
	}

	private static void panel(GuiGraphics g, int mid, int y, String text, float full, int color) {
		int w = Math.max(120, Theme.font().width(text) + 14);
		Theme.chip(g, mid - w / 2, y, w, 20, 0xd817110d);
		Theme.textCenter(g, text, mid, y + 3, w - 8, Theme.TEXT);
		Theme.bar(g, mid - w / 2 + 6, y + 13, w - 12, 3, full, color);
	}
}
