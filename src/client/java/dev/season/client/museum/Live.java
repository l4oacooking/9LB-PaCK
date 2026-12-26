package dev.season.client.museum;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.museum.Exhibit;
import dev.season.museum.Halls;
import dev.season.museum.Kinds;
import dev.season.museum.Ledger;
import dev.season.museum.MuseumNet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** What the server has told us about the museum, and small things all its menus draw. */
final class Live {
	/** Null until a menu asked for it. */
	static MuseumNet.State state;
	/** The same finds as a book, to count and sort with the server's own code. */
	static Ledger ledger = Ledger.EMPTY;
	static final Map<String, MuseumNet.Entry> FINDS = new LinkedHashMap<>();
	private static final Map<String, ItemStack> STACKS = new HashMap<>();

	private Live() {}

	static void set(MuseumNet.State s) {
		state = s;
		FINDS.clear();
		Map<String, Ledger.Find> finds = new LinkedHashMap<>();
		for (MuseumNet.Entry e : s.finds()) { FINDS.put(e.id(), e); finds.put(e.id(), new Ledger.Find(e.who(), 0, e.pay())); }
		ledger = new Ledger(finds, 0);
	}
	static void clear() { state = null; ledger = Ledger.EMPTY; FINDS.clear(); STACKS.clear(); }

	private static CustomPacketPayload last;
	private static long sent;
	/** For everything that can be done once: a double click must not get "already done" as the answer. */
	static void send(CustomPacketPayload m) {
		long now = Util.getMillis();
		if (m.equals(last) && now - sent < 700) return;
		last = m;
		sent = now;
		ClientNet.send(m);
	}

	static UUID me() { return Minecraft.getInstance().player.getUUID(); }
	static String name(UUID who) { return who.equals(me()) ? "You" : state == null ? "Somebody" : state.name(who); }

	static ItemStack stack(Exhibit e) { return STACKS.computeIfAbsent(e.id(), id -> Kinds.stack(e, Minecraft.getInstance().level.registryAccess())); }
	static String name(Exhibit e) { return Kinds.name(stack(e)) + (e.variant().isEmpty() ? "" : " (" + Halls.horn(e.variant()) + ")"); }

	static Identifier picture(String name) { return Season.id("textures/gui/museum/" + name + ".png"); }
	static void picture(GuiGraphics g, String name, int x, int y, int w, int h) { g.blit(RenderPipelines.GUI_TEXTURED, picture(name), x, y, 0, 0, w, h, w, h); }

	/** An item larger or smaller than usual. {@code scale} 2 = 32 pixels. */
	static void item(GuiGraphics g, ItemStack stack, float x, float y, float scale) {
		if (stack.isEmpty()) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.renderFakeItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	/** The real face while the player is here, else one of the game's own, always the same for a player. */
	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(who);
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xff0d0906);
		PlayerFaceRenderer.draw(g, info != null ? info.getSkin() : DefaultPlayerSkin.get(who), x, y, size);
	}

	/** The colour of how rare something is. */
	static int color(Exhibit.Rank r) { return switch (r) { case COMMON -> Theme.DIM; case UNCOMMON -> Theme.GREEN; case RARE -> Theme.BLUE; case VERY_RARE -> 0xffc79be8; case LEGEND -> Theme.AMBER; }; }

	/** A little brass plate with one engraved line. */
	static void plate(GuiGraphics g, String s, int x, int y, int w) {
		Theme.chip(g, x, y, w, 13, 0xff0d0906);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + 12, 0xffe3bf6a, 0xffa9843a);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xfff6dd98);
		g.fill(x + 3, y + 6, x + 4, y + 7, 0xff5a4218);
		g.fill(x + w - 4, y + 6, x + w - 3, y + 7, 0xff5a4218);
		Theme.textCenter(g, s, x + w / 2, y + 3, w - 14, 0xff3a2710);
	}
}
