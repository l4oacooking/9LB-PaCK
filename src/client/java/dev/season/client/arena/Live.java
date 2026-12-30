package dev.season.client.arena;

import dev.season.Season;
import dev.season.arena.Talk;
import dev.season.client.ui.Theme;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;

/** What the server has told this player about the tournament, and small things all its pictures need. */
final class Live {
	static final Talk.State NOTHING = new Talk.State(List.of(), List.of(), List.of(), 1, 0);
	static Talk.State state = NOTHING;
	static Talk.Call call = Talk.Call.NONE;
	static Talk.Inside inside = Talk.Inside.NONE;
	static List<String> board = List.of();
	static Talk.Point point = Talk.Point.NONE;
	static Talk.Title title;
	/** An elytra does not open now. */
	static boolean clipped;
	/** When these came, in milliseconds, so that clocks run on between two messages. */
	static long callAt, insideAt, titleAt;

	private Live() {}

	static void reset() {
		state = NOTHING;
		call = Talk.Call.NONE;
		inside = Talk.Inside.NONE;
		board = List.of();
		point = Talk.Point.NONE;
		title = null;
		clipped = false;
	}

	private static int run(int ticks, long since) { return Math.max(0, ticks - (int) ((Util.getMillis() - since) / 50)); }
	/** Ticks until the tournament starts, while everybody decides. */
	static int callLeft() { return run(call.left(), callAt); }
	/** The part of the time to decide that is left, 0 to 1. */
	static double callPart() { return callLeft() / (double) Math.max(1, call.whole()); }
	/** Ticks until everybody can move. */
	static int count() { return run(inside.count(), insideAt); }
	static int timeLeft() { return run(inside.left(), insideAt); }
	static boolean in() { return inside.role() != Talk.Role.NONE; }
	/** Asks a little longer than the clock says, because the start comes from the server. */
	static boolean frozen() { return in() && inside.count() > 0; }

	/** "0:42" */
	static String clock(int ticks) { int s = (ticks + 19) / 20; return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }

	static String name(UUID who) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		return info == null ? "Somebody" : info.getProfile().name();
	}
	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		Identifier skin = (info != null ? info.getSkin() : mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(who)).playerSkin()).body().texturePath();
		PlayerFaceRenderer.draw(g, skin, x, y, size, true, false, -1);
	}

	/** A picture of this part, as big as it was drawn. */
	static void picture(GuiGraphics g, String name, int x, int y, int w, int h) { part(g, name, x, y, 0, 0, w, h, w, h); }
	/** A piece of a picture that is {@code tw} x {@code th} big. */
	static void part(GuiGraphics g, String name, int x, int y, int u, int v, int w, int h, int tw, int th) {
		g.blit(RenderPipelines.GUI_TEXTURED, Season.id("textures/gui/arena/" + name + ".png"), x, y, u, v, w, h, w, h, tw, th);
	}

	/**
	 * The picture of where it is played, cut to this size, with a brass frame. Without enough room there is none, because the rules are more important.
	 * @return the height it took, with the space below it
	 */
	static int view(GuiGraphics g, int field, int x, int y, int w, int room) {
		int h = Math.min(room - 6, VIEW_H);
		if (h < 20) return 0;
		w = Math.min(w, VIEW_W);
		String name = switch (field) { case 0 -> "view_town"; case 1 -> "view_wild"; case 3 -> "view_here"; default -> "view_void"; };
		Theme.outline(g, x - 1, y - 1, w + 2, h + 2, Theme.BRASS, Theme.BRASS_DARK, 0xff5c4419);
		// The sky is what can be missed first.
		part(g, name, x, y, (VIEW_W - w) / 2, (VIEW_H - h) * 2 / 3, w, h, VIEW_W, VIEW_H);
		return h + 6;
	}
	/** How high this text gets. */
	static int lines(String text, int w) { return Theme.font().split(net.minecraft.network.chat.FormattedText.of(text), w).size() * 10; }
	static final int VIEW_W = 240, VIEW_H = 44;
	static String where(int field) { return switch (field) { case 0 -> "A copy of our town"; case 1 -> "Wild land nobody knows"; case 3 -> "Right where you are"; default -> "An arena of its own"; }; }
}
