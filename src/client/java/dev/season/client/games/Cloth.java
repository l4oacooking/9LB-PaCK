package dev.season.client.games;

import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.games.Near;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The blindfold: a dark cloth over the whole screen, with the seconds left. It drops down when it is put on and is pulled up when it comes off. */
final class Cloth {
	private static final Identifier WEAVE = Season.id("textures/gui/games/cloth.png"), HEM = Season.id("textures/gui/games/cloth_hem.png");
	private static final int SIZE = 128, HEM_H = 24;
	private static final long SLIDE = 450;
	/** When it was put on, when it should come off, and when it really came off. The server says when: its minute can be longer than ours. 0 = never. */
	private static long on, until, off;

	private Cloth() {}

	static void put(int ticks) {
		long now = Util.getMillis();
		if (ticks > 0) { if (on == 0 || off > 0) { on = now; sound(.8f); } off = 0; until = now + ticks * 50L; }
		else if (on > 0 && off == 0) { off = now; sound(1.2f); }
	}
	static void off() { on = 0; }
	private static void sound(float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOOL_PLACE, pitch, 1)); }

	/** 1 = covers everything, 0 = away. */
	private static double down(long now) {
		double in = Math.min(1, (now - on) / (double) SLIDE), out = off == 0 ? 1 : 1 - (now - off) / (double) SLIDE;
		return Mth.smoothstep(Mth.clamp(Math.min(in, out), 0, 1));
	}

	static void draw(GuiGraphics g) {
		long now = Util.getMillis();
		if (on == 0) return;
		// If the message to take it off never comes, nobody has to stay blind.
		if (off == 0 && now > until + 20000) off = now;
		if (off > 0 && now > off + SLIDE) { on = 0; return; }
		double down = down(now);
		int w = g.guiWidth(), h = g.guiHeight(), bottom = (int) Math.round((h + HEM_H) * down) - HEM_H;
		// Breathes a little, as cloth in front of a face does.
		int sway = (int) Math.round(Math.sin(now / 900.0) * 2);
		for (int y = bottom - SIZE; y > -SIZE; y -= SIZE) for (int x = -8; x < w; x += SIZE) g.blit(RenderPipelines.GUI_TEXTURED, WEAVE, x + sway, y, 0, 0, SIZE, SIZE, SIZE, SIZE);
		for (int x = -8; x < w; x += SIZE) g.blit(RenderPipelines.GUI_TEXTURED, HEM, x + sway, bottom, 0, 0, SIZE, HEM_H, SIZE, HEM_H);
		g.fillGradient(0, 0, w, Math.max(0, Math.min(h, bottom) / 3), 0xa0000000, 0x00000000);
		if (down < 1) return;
		g.fillGradient(0, h * 2 / 3, w, h, 0x00000000, 0xa0000000);
		int left = Math.max(1, (int) ((until - now) / 50));
		// The card with the role lies in the middle at first.
		if (RoleCard.shown()) return;
		String clock = Near.clock(left);
		float scale = 4;
		Theme.big(g, clock, (int) (w / 2 - Theme.font().width(clock) * scale / 2) + 1, h / 2 - 25, scale, 0xff120c0a);
		Theme.big(g, clock, (int) (w / 2 - Theme.font().width(clock) * scale / 2), h / 2 - 27, scale, left < 200 ? Theme.AMBER : Theme.BRASS_LIGHT);
		Theme.textCenter(g, "No peeking. They are hiding.", w / 2, h / 2 + 14, w - 20, Theme.DIM);
	}
}
