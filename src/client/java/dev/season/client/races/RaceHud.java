package dev.season.client.races;

import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.client.ui.TopEdge;
import dev.season.races.RacesNet.Hud;
import dev.season.races.RacesNet.Phase;
import dev.season.races.Standing;
import dev.season.races.Time;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/** What is on the screen during a race: the clock, how far one is, where the next plate is, and who is ahead. */
final class RaceHud {
	private static final int NAMES = 6;

	private RaceHud() {}

	static void draw(GuiGraphics g, float partial) {
		Hud h = RacesClient.hud;
		Minecraft mc = Minecraft.getInstance();
		if (h.phase() == Phase.NONE || mc.player == null || mc.options.hideGui) return;
		int mid = g.guiWidth() / 2;
		switch (h.phase()) {
			case GATHER -> gather(g, h, mid);
			case COUNT -> { panel(g, h, mid, partial); count(g, mid, g.guiHeight()); }
			case RUN -> { panel(g, h, mid, partial); order(g, h); go(g, mid, g.guiHeight()); }
			case WAIT -> { waiting(g, h, mid); order(g, h); }
			default -> {}
		}
	}

	/** A small piece of walnut with a brass rim, a little see-through. */
	private static void plate(GuiGraphics g, int x, int y, int w, int h) {
		Theme.chip(g, x + 1, y + 2, w, h, 0x50000000);
		Theme.chip(g, x, y, w, h, 0xe0241811);
		Theme.outline(g, x, y, w, h, Theme.BRASS, Theme.BRASS_DARK, Theme.WALNUT);
	}

	private static void gather(GuiGraphics g, Hud h, int mid) {
		TopEdge.take(h.in() ? 54 : 42);
		String who = String.join(", ", h.names());
		String below = h.in() ? h.names().size() < 2 ? "Waiting for others at the start" : who : h.fee() > 0 ? "Right-click the start to join for " + Money.text(h.fee()) : "Step up to the start to join";
		int w = Math.min(g.guiWidth() - 20, Math.max(170, Math.max(Theme.font().width(h.name()) + 60, Theme.font().width(below) + 20))), x = mid - w / 2;
		plate(g, x, 6, w, 34);
		Theme.text(g, h.name(), x + 8, 12, w - 50, Theme.BRASS_LIGHT);
		Theme.textRight(g, (RacesClient.ticks() + 19) / 20 + " s", x + w - 8, 12, 40, Theme.TEXT);
		Theme.text(g, below, x + 8, 25, w - 16, h.in() ? Theme.GREEN : Theme.DIM);
		Theme.bar(g, x + 2, 37, w - 4, 1, RacesClient.ticks() / 300.0, Theme.BRASS);
		// Whoever stands there is in by themselves, so they must know how to get out.
		if (h.in() && Minecraft.getInstance().screen == null) shadow(g, "Right-click the start to begin now or to leave", mid, 44, Theme.DIM);
	}

	/** Arrow, clock, and the plate one is on the way to. */
	private static void panel(GuiGraphics g, Hud h, int mid, float partial) {
		int w = 156, x = mid - w / 2, y = 6;
		TopEdge.take(42);
		plate(g, x, y, w, 34);
		boolean run = h.phase() == Phase.RUN;
		Theme.big(g, Time.text(run ? RacesClient.ticks() : 0), x + 40, y + 6, 1.5f, run ? Theme.TEXT : Theme.FAINT);
		int left = h.checkpoints() + 1, now = h.passed() % left;
		String way = h.checkpoints() == 0 ? "To the finish" : now == h.checkpoints() ? h.laps() > 1 && h.passed() / left + 1 < h.laps() ? "To the line" : "To the finish" : "Checkpoint " + (now + 1) + " of " + h.checkpoints();
		Theme.text(g, way, x + 40, y + 22, w - 46, Theme.DIM);
		if (h.laps() > 1) { Theme.textRight(g, "Lap", x + w - 8, y + 5, 30, Theme.DIM); Theme.textRight(g, Math.min(h.laps(), h.passed() / left + 1) + "/" + h.laps(), x + w - 8, y + 14, 30, Theme.BRASS_LIGHT); }
		arrow(g, h, x + 20, y + 13, partial);

		// The difference to the own best run, for a moment after every plate.
		long since = Util.getMillis() - RacesClient.apartAt;
		int under = y + 38;
		if (run && h.apart() != Hud.NO_TIME && since < 3000) {
			String s = Time.apart(h.apart()) + " s";
			int sw = Theme.font().width(s) + 12;
			Theme.chip(g, mid - sw / 2, under, sw, 13, h.apart() <= 0 ? 0xe02f4a22 : 0xe05c2219);
			Theme.textCenter(g, s, mid, under + 3, sw, h.apart() <= 0 ? 0xffc5eaa5 : 0xffffb9a9);
			under += 16;
		}
		if (!h.note().isEmpty()) { shadow(g, h.note(), mid, under + 1, Theme.TEXT); under += 11; }
		if (!run) return;
		if (RacesClient.held > 6) {
			shadow(g, "Give up", mid, under + 2, Theme.RED);
			Theme.bar(g, mid - 40, under + 13, 80, 3, (double) RacesClient.held / RacesClient.GIVE_UP, Theme.RED);
		} else if (RacesClient.ticks() < 160) shadow(g, Minecraft.getInstance().options.keySwapOffhand.getTranslatedKeyMessage().getString() + ": back to the last checkpoint, hold: give up", mid, under + 2, Theme.DIM);
	}

	private static void shadow(GuiGraphics g, String s, int mid, int y, int color) { g.drawString(Theme.font(), s, mid - Theme.font().width(s) / 2, y, color, true); }

	/** Points to the next plate, as one looks right now. */
	private static void arrow(GuiGraphics g, Hud h, int x, int y, float partial) {
		LocalPlayer p = Minecraft.getInstance().player;
		Vec3 to = Vec3.atCenterOf(h.next()).subtract(p.getEyePosition(partial));
		double far = to.horizontalDistance();
		float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - p.getViewYRot(partial));
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		// Right above or below there is no direction.
		if (far > 1.5) g.pose().rotate(turn * Mth.DEG_TO_RAD);
		RacesClient.picture(g, far > 1.5 ? "arrow" : "here", -8, -8, 16, 16);
		g.pose().popMatrix();
		int up = (int) Math.round(to.y + p.getEyeHeight() - .5);
		String s = (int) Math.round(far) + " m";
		if (Math.abs(up) > 3 && far < 12) s = (up > 0 ? "+" : "") + up;
		Theme.textCenter(g, s, x, y + 10, 36, Theme.BRASS_LIGHT);
	}

	private static void number(GuiGraphics g, String s, int mid, int height, float k, int color) {
		int w = Theme.font().width(s);
		g.pose().pushMatrix();
		g.pose().translate(mid, height * .36f);
		g.pose().scale(k, k);
		g.drawString(Theme.font(), s, -w / 2, -4, color, true);
		g.pose().popMatrix();
	}

	private static void count(GuiGraphics g, int mid, int height) {
		float t = Math.max(0, RacesClient.hud.ticks() - (Util.getMillis() - RacesClient.hudAt) / 50f);
		int n = Mth.ceil(t / 20);
		// Each number jumps in big and settles.
		if (n >= 1 && n <= 3) number(g, "" + n, mid, height, 5 + 3 * Math.max(0, t / 20 - n + .3f), n == 1 ? 0xffffb347 : 0xfff6ead0);
	}

	private static void go(GuiGraphics g, int mid, int height) {
		long since = Util.getMillis() - RacesClient.goAt;
		if (since < 900) number(g, "GO!", mid, height, 5 + since / 450f, (int) (Math.max(4, 255 - Math.max(0, since - 400) / 2)) << 24 | 0x8fe46a);
	}

	private static void order(GuiGraphics g, Hud h) {
		List<String> names = h.names();
		if (names.size() < 2) return;
		// On a small window the clock in the middle needs the whole upper edge.
		int w = 96, x = 6, y = g.guiWidth() / 2 - 88 > x + w ? 6 : 46, n = Math.min(NAMES, names.size());
		plate(g, x, y, w, n * 11 + 19);
		Theme.text(g, Standing.word(h.place()) + " place", x + 7, y + 5, w - 14, Theme.BRASS_LIGHT);
		// Around the own name, if there are more than fit.
		int from = Mth.clamp(h.place() - 1 - n / 2, 0, names.size() - n);
		for (int i = from; i < from + n; i++) {
			int ly = y + 17 + (i - from) * 11;
			boolean me = i == h.place() - 1;
			if (me) g.fill(x + 3, ly - 1, x + w - 3, ly + 9, 0x50c9a24b);
			Theme.text(g, i + 1 + "", x + 7, ly, 12, medal(i));
			Theme.text(g, names.get(i), x + 20, ly, w - 27, me ? Theme.TEXT : Theme.DIM);
		}
	}

	static int medal(int i) { return i == 0 ? 0xffffd35c : i == 1 ? 0xffd0d6dc : i == 2 ? 0xffd98d52 : Theme.FAINT; }

	/** Done, or out; the others are still on the way. */
	private static void waiting(GuiGraphics g, Hud h, int mid) {
		int w = 170, x = mid - w / 2;
		plate(g, x, 6, w, 34);
		// The own time comes in the field for the fee, which nobody needs any more now.
		boolean there = h.fee() > 0;
		Theme.text(g, there ? "At the finish" : h.note().isEmpty() ? "Out of the race" : h.note(), x + 8, 12, w - 64, there ? Theme.GREEN : Theme.RED);
		if (there) Theme.textRight(g, Time.text((int) h.fee()), x + w - 8, 12, 60, Theme.TEXT);
		int s = (RacesClient.ticks() + 19) / 20;
		Theme.text(g, there && !h.note().isEmpty() ? h.note() : "The others have " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60 + " left", x + 8, 25, w - 16, Theme.DIM);
	}
}
