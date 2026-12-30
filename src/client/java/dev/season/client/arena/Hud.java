package dev.season.client.arena;

import dev.season.arena.Talk;
import dev.season.client.ClientNet;
import dev.season.client.arena.mixin.BossBars;
import dev.season.client.ui.Theme;
import dev.season.client.ui.TopEdge;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/** What is on the screen while a tournament is about to start or running. Nothing of it is in the chat. */
final class Hud {
	private static final int TITLE_SHOWN = 4000, FADE = 300;
	/** Whom somebody who watches has looked at last. */
	private static UUID watched;

	private Hud() {}

	static void draw(GuiGraphics g, float partial) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || mc.getDebugOverlay().showDebugScreen()) return;
		if (!Live.in()) { invitation(g, mc); soon(g, mc); return; }
		board(g);
		if (Live.point.on()) compass(g, mc.player, partial);
		if (Live.inside.role() == Talk.Role.WATCHES) living(g);
		// A window lies above all of this anyway; the big words would only shine through at its edges.
		if (mc.screen != null) return;
		if (Live.frozen()) countdown(g); else title(g);
	}

	/** Minecraft draws a bar with its name every 19 pixels, from the very top, but not below a third of the screen. */
	private static final int BAR = 19;
	/** Room for the line that a race shows below its panel. */
	private static final int LINE = 14;

	/** Minecraft's own bars, one of which says that a big game starts by itself. They stay clear of what the mod shows at the top, and the other way round. */
	static void bars(GuiGraphics g, Runnable draw) {
		int n = Minecraft.getInstance().gui.getBossOverlay() instanceof BossBars b ? b.season$arena$all().size() : Live.call.byItself() || Live.call.here() ? 1 : 0;
		if (n == 0) { draw.run(); return; }
		int down = TopEdge.others() == 0 ? 0 : TopEdge.others() + LINE;
		TopEdge.bars(down + Math.min(n * BAR, g.guiHeight() / 3 + BAR));
		g.pose().pushMatrix();
		g.pose().translate(0, down);
		draw.run();
		g.pose().popMatrix();
	}

	private static String phoneKey() { return KeyMapping.createNameSupplier("key.season.phone").get().getString(); }

	// ---- before it starts

	/** A small card at the left side: whether there is one, and whether you are in. */
	private static void invitation(GuiGraphics g, Minecraft mc) {
		Talk.Call c = Live.call;
		if (mc.screen != null || c.stage() == Talk.Stage.NONE || c.stage() == Talk.Stage.PLAY || c.mine() == 2) return;
		// The big words say the same at that moment, and a long line of them reaches over here.
		if (c.here() && Live.title != null) return;
		boolean ask = c.stage() == Talk.Stage.ASK;
		// Nobody but the hunted one ever sees that it is them.
		boolean hunted = c.drawn(), here = c.here();
		int w = 132, note = c.note().isEmpty() ? 0 : Live.lines(c.note(), 120) + 3, h = 33 + note, x = 5, y = g.guiHeight() / 3;
		Theme.chip(g, x, y, w, h, c.mine() == 1 ? Theme.BRASS : Theme.BRASS_DARK);
		Theme.chip(g, x + 1, y + 1, w - 2, h - 2, Theme.SCREEN);
		g.renderItem(c.icon(), x + 5, y + 5);
		Theme.text(g, c.title(), x + 25, y + 5, w - 30, Theme.TEXT);
		Theme.text(g, c.mine() == 1 ? ask ? (hunted ? "Run! " : here ? "Right here, " : "You play, ") + Live.clock(Live.callLeft()) : here ? "It starts" : "Making the land" : "Phone (" + phoneKey() + "): join?", x + 25, y + 15, w - 30, hunted ? Theme.RED : c.mine() == 1 ? Theme.GREEN : Theme.AMBER);
		if (note > 0) { Theme.paragraph(g, c.note(), x + 6, y + 26, 120, Theme.AMBER); }
		Theme.bar(g, x + 5, y + h - 6, w - 10, 2, ask ? Live.callPart() : c.percent() / 100.0, ask && Live.callLeft() < 200 ? Theme.AMBER : Theme.BRASS);
	}

	/** A game right where everybody is has no countdown of its own: it is counted down here, and then they are in the middle of it. */
	private static void soon(GuiGraphics g, Minecraft mc) {
		// The big words wait until a menu is closed. They are the only sign the hunted one gets at once.
		if (mc.screen != null) { if (Live.title != null) Live.titleAt = Util.getMillis(); return; }
		Talk.Call c = Live.call;
		int left = Live.callLeft();
		if (c.here() && c.mine() == 1 && c.stage() == Talk.Stage.ASK && left > 0 && left <= 100) number(g, left); else title(g);
	}

	// ---- while it runs

	/** The lines of the round at the right side, with the clock on top. "Alive: 3" becomes a word on the left and a number on the right. */
	private static void board(GuiGraphics g) {
		List<String> lines = Live.board;
		int w = Theme.font().width(Live.inside.title()) + 18;
		for (String l : lines) w = Math.max(w, Theme.font().width(l) + 20);
		w = Mth.clamp(w, 84, 150);
		int clock = Live.timeLeft(), h = 17 + lines.size() * 10 + (clock > 0 ? 13 : 0) + (lines.isEmpty() ? 0 : 3), x = g.guiWidth() - w - 4, y = Math.max(30, g.guiHeight() / 2 - h / 2 - 10);
		Theme.chip(g, x, y, w, h, 0xd086662a);
		Theme.chip(g, x + 1, y + 1, w - 2, h - 2, 0xd817110d);
		Theme.textCenter(g, Live.inside.title(), x + w / 2, y + 5, w - 10, Theme.BRASS_LIGHT);
		g.fill(x + 5, y + 15, x + w - 5, y + 16, Theme.LINE);
		y += 19;
		if (clock > 0) {
			boolean soon = clock < 60 * 20;
			Theme.text(g, "Time", x + 6, y, 40, Theme.DIM);
			Theme.textRight(g, Live.clock(clock), x + w - 6, y, 50, soon && clock / 10 % 2 == 0 ? Theme.RED : soon ? Theme.AMBER : Theme.TEXT);
			y += 13;
		}
		for (String l : lines) {
			int cut = l.indexOf(": ");
			if (cut < 0) Theme.text(g, l, x + 6, y, w - 12, Theme.TEXT);
			else {
				int right = Theme.textRight(g, l.substring(cut + 2), x + w - 6, y, w - 40, Theme.TEXT);
				Theme.text(g, l.substring(0, cut), x + 6, y, w - 16 - right, Theme.DIM);
			}
			y += 10;
		}
	}

	private static final String[] WINDS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };
	/** A ribbon in a brass frame that turns with the head, as if one looked at a compass from the side. The marker sits where the target is, or at the edge when it is behind. */
	private static void compass(GuiGraphics g, LocalPlayer p, float partial) {
		int w = 182, x = (g.guiWidth() - w) / 2, y = 5, mid = x + w / 2;
		TopEdge.take(38);
		Live.picture(g, "compass", x, y, w, 20);
		float yaw = p.getViewYRot(partial);
		// 1.1 pixels per degree: the ribbon shows a good third of the way around.
		g.enableScissor(x + 6, y, x + w - 6, y + 20);
		for (int a = 0; a < 360; a += 15) {
			float off = Mth.wrapDegrees(a - yaw) * 1.1f;
			if (Math.abs(off) > w / 2f) continue;
			int px = Math.round(mid + off);
			if (a % 45 == 0) Theme.textCenter(g, WINDS[a / 45], px + 1, y + 6, 20, a % 90 == 0 ? Theme.PAPER : Theme.FAINT); else g.fill(px, y + 8, px + 1, y + 12, Theme.LINE);
		}
		g.disableScissor();
		Vec3 to = Live.point.at().subtract(p.getEyePosition(partial));
		float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - yaw) * 1.1f;
		int most = w / 2 - 10, at = mid + Math.round(Mth.clamp(off, -most, most));
		Live.picture(g, Math.abs(off) > most ? off < 0 ? "needle_left" : "needle_right" : "needle", at - 5, y + 4, 11, 12);
		String text = (Live.point.label().isEmpty() ? "" : Live.point.label() + "  ") + Math.round(to.horizontalDistance()) + " m";
		int tw = Theme.font().width(text) + 10;
		Theme.chip(g, mid - tw / 2, y + 21, tw, 12, 0xc017110d);
		Theme.textCenter(g, text, mid, y + 23, w, Theme.TEXT);
	}

	/** Who is still in it, for those who watch. */
	private static void living(GuiGraphics g) {
		List<UUID> all = Live.inside.alive();
		// As many as fit on the screen; the others come up when one is out.
		int most = Math.max(1, (g.guiHeight() - 120) / 13), n = Math.min(most, all.size()), x = 4, y = Math.max(20, (g.guiHeight() - n * 13) / 2 - 21);
		if (n == 0) return;
		// Whoever is out does not have to wait for the end, and has no phone in the hand that would remind them.
		String home = "Phone (" + phoneKey() + "): go home";
		int w = Math.max(104, Theme.font().width(home) + 12);
		Theme.chip(g, x, y, w, n * 13 + 38, 0xd086662a);
		Theme.chip(g, x + 1, y + 1, w - 2, n * 13 + 36, 0xd817110d);
		Theme.text(g, "Still in it", x + 6, y + 4, w - 12, Theme.BRASS_LIGHT);
		for (int i = 0; i < n; i++) {
			int ry = y + 15 + i * 13;
			boolean on = all.get(i).equals(watched);
			if (on) g.fill(x + 3, ry - 1, x + w - 3, ry + 11, 0x50c9a24b);
			Live.face(g, all.get(i), x + 6, ry, 10);
			Theme.text(g, Live.name(all.get(i)), x + 20, ry + 1, w - 26, on ? Theme.TEXT : Theme.DIM);
		}
		Theme.text(g, "Click: next one", x + 6, y + 17 + n * 13, w - 10, Theme.FAINT);
		Theme.text(g, home, x + 6, y + 27 + n * 13, w - 10, Theme.FAINT);
	}

	/** To the next one who is still in it. */
	static void next() {
		List<UUID> all = Live.inside.alive();
		if (all.isEmpty()) return;
		watched = all.get((all.indexOf(watched) + 1) % all.size());
		ClientNet.send(new Talk.Press(Talk.Click.WATCH, watched));
	}

	private static void countdown(GuiGraphics g) {
		int left = Live.count(), n = (left + 19) / 20;
		if (n > 5) { words(g, Live.inside.title(), "Get ready. It starts in " + n, g.guiWidth() / 2, g.guiHeight() / 4, 1); return; }
		if (n > 0) number(g, left);
	}
	private static void number(GuiGraphics g, int left) {
		int mid = g.guiWidth() / 2, y = g.guiHeight() / 4, n = (left + 19) / 20;
		// Every number comes in big and settles.
		float t = 1 - (left % 20 == 0 ? 1 : left % 20 / 20f), size = 4 + 2 * (float) Math.pow(1 - Math.min(1, t * 2.5f), 2);
		String s = Integer.toString(n);
		big(g, s, mid, y, size, n <= 3 ? Theme.AMBER : Theme.TEXT, 1);
	}

	private static void title(GuiGraphics g) {
		if (Live.title == null) return;
		long t = Util.getMillis() - Live.titleAt;
		// The end stays until everybody is home.
		long shown = Live.inside.over() ? Long.MAX_VALUE / 2 : TITLE_SHOWN;
		if (t > shown) { Live.title = null; return; }
		words(g, Live.title.title(), Live.title.below(), g.guiWidth() / 2, g.guiHeight() / 4, Math.clamp(Math.min(t, shown - t) / (float) FADE, 0, 1));
	}

	private static void words(GuiGraphics g, String title, String below, int mid, int y, float seen) {
		if (seen < 0.05f) return;
		if (!title.isEmpty()) {
			// As big as fits.
			float size = Math.min(3, (g.guiWidth() - 40f) / Math.max(1, Theme.font().width(title)));
			big(g, title, mid, y, size, Theme.BRASS_LIGHT, seen);
			y += (int) (size * 9) + 5;
		}
		if (below.isEmpty()) return;
		int w = Math.min(g.guiWidth() - 20, Theme.font().width(below) + 16);
		Theme.chip(g, mid - w / 2, y, w, 15, alpha(0xc017110d, seen));
		Theme.textCenter(g, below, mid, y + 4, w - 8, alpha(Theme.TEXT, seen));
	}

	/** Centred, with a dark edge so that it can be read in front of snow and sky. */
	private static void big(GuiGraphics g, String s, int mid, int y, float size, int color, float seen) {
		float w = Theme.font().width(s) * size;
		for (int[] d : new int[][] { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } }) Theme.big(g, s, Math.round(mid - w / 2) + d[0] * Math.max(1, Math.round(size / 2)), y + d[1] * Math.max(1, Math.round(size / 2)), size, alpha(0xff24150b, seen));
		Theme.big(g, s, Math.round(mid - w / 2), y, size, alpha(color, seen));
	}
	private static int alpha(int color, float seen) { return Math.round((color >>> 24) * seen) << 24 | color & 0xffffff; }
}
