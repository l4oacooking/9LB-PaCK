package dev.season.client.phone;

import dev.season.Season;
import dev.season.api.Notify;
import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.client.ui.TopEdge;
import java.util.ArrayDeque;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Notifications that slide in at the top of the screen, one after the other. */
public final class Banners {
	private static final int W = 200, LINES = 4;
	/** For one line of text; every further line gets more time to be read. */
	private static final long SHOWN = 5000, LINE = 2000, SLIDE = 250;
	private static final ArrayDeque<Notify.Notice> WAITING = new ArrayDeque<>();
	private static List<Notify.Notice> list = List.of();
	private static Notify.Notice now;
	private static long since, shown;
	private static List<FormattedCharSequence> lines = List.of();
	private static final ItemStack PHONE = new ItemStack(Season.PHONE);

	private Banners() {}

	/** What the phone's list shows, newest first. */
	static List<Notify.Notice> list() { return list; }

	public static void init() {
		ClientNet.on(Notify.Notices.TYPE, m -> {
			list = m.list();
			// After a long absence only the last few slide in, the rest is in the list.
			for (int i = Math.min(Math.min(m.fresh(), 4), m.list().size()) - 1; i >= 0; i--) WAITING.add(m.list().get(i));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { WAITING.clear(); list = List.of(); now = null; }));
		HudElementRegistry.addFirst(Season.id("top_edge"), (g, delta) -> TopEdge.frame());
		HudElementRegistry.addLast(Season.id("banners"), (g, delta) -> draw(g));
	}

	private static void draw(GuiGraphics g) {
		long t = Util.getMillis();
		if (now != null && t - since > shown) now = null;
		if (now == null) {
			now = WAITING.poll();
			if (now == null) return;
			since = t;
			List<FormattedCharSequence> all = Theme.font().split(FormattedText.of(now.text()), W - 32);
			lines = all.subList(0, Math.min(LINES, all.size()));
			shown = SHOWN + LINE * Math.max(0, lines.size() - 1);
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f, 0.4f));
		}
		double in = Math.min(1, Math.min(t - since, shown - (t - since)) / (double) SLIDE);
		int h = 18 + 10 * Math.max(1, lines.size()), x = (g.guiWidth() - W) / 2, y = (int) Math.round(-h + (h + 5 + TopEdge.taken()) * (1 - Math.pow(1 - in, 3)));
		Theme.chip(g, x, y, W, h, Theme.BRASS_DARK);
		Theme.chip(g, x + 1, y + 1, W - 2, h - 2, Theme.SCREEN);
		icon(g, now, x + 5, y + 6);
		Theme.text(g, now.title(), x + 26, y + 5, W - 32, Theme.TEXT);
		for (int i = 0; i < lines.size(); i++) g.drawString(Theme.font(), lines.get(i), x + 26, y + 16 + 10 * i, Theme.DIM, false);
	}

	/** The icon of its app, or the phone if it belongs to none. */
	static void icon(GuiGraphics g, Notify.Notice n, int x, int y) {
		PhoneApps.App app = PhoneApps.get(n.app());
		if (app != null) g.blit(RenderPipelines.GUI_TEXTURED, app.icon(), x, y, 0, 0, 16, 16, 32, 32, 32, 32); else g.renderItem(PHONE, x, y);
	}
}
