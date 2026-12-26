package dev.season.client.events;

import dev.season.Season;
import dev.season.events.Paper;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/** Prints the newspaper onto the screen. */
final class Press implements Paper.Ink {
	private static final FontDescription BODY = new FontDescription.Resource(Season.id("events_body")), HEAD = new FontDescription.Resource(Season.id("events_head"));
	private static final Identifier TITLE = Season.id("textures/gui/events/title.png"), SHEET = Season.id("textures/gui/events/paper.png");
	/** Set before every picture; for measuring it is not needed. */
	GuiGraphics g;

	private static Component set(Paper.Type type, String s) { return Component.literal(s).withStyle(style -> style.withFont(type == Paper.Type.BODY ? BODY : HEAD)); }

	@Override public int width(Paper.Type type, String s) { int w = Minecraft.getInstance().font.width(set(type, s)); return type == Paper.Type.BIG ? w * 2 : w; }

	@Override public void text(Paper.Type type, String s, int x, int y, int color) {
		Font font = Minecraft.getInstance().font;
		// Minecraft sets letters with their feet on one line; the headline type stands 3 higher than its own.
		if (type != Paper.Type.BIG) { g.drawString(font, set(type, s), x, y + (type == Paper.Type.HEAD ? 3 : 0), color, false); return; }
		g.pose().pushMatrix();
		g.pose().translate(x, y + 6);
		g.pose().scale(2, 2);
		g.drawString(font, set(type, s), 0, 0, color, false);
		g.pose().popMatrix();
	}

	@Override public void fill(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }
	@Override public void title(int x, int y) { g.blit(RenderPipelines.GUI_TEXTURED, TITLE, x, y, 0, 0, Paper.TITLE_W, Paper.TITLE_H, Paper.TITLE_W, Paper.TITLE_H); }
	@Override public void art(String name, int x, int y, int w, int h, int u, int v) { engraving(g, name, x, y, w, h, u, v); }
	@Override public void face(Object who, int x, int y, int size) { if (who instanceof UUID id) face(g, id, x, y, size); }

	@Override public void thing(Object picture, int x, int y, int size) {
		if (picture instanceof ItemStack s) CrateRenderer.still(g, s, x, y, size);
	}

	private static void engraving(GuiGraphics g, String name, int x, int y, int w, int h, int u, int v) {
		Identifier id = Season.id("textures/gui/events/art_" + (name.matches("[a-z]+") ? name : "press") + ".png");
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, Paper.ART_W, Paper.ART_H);
	}

	/** The best part of an engraving, cut out and glued onto something else than a newspaper. */
	static void cutting(GuiGraphics g, String name, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, 0xff120c08);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xffe9dfc2);
		int[] at = Paper.cut(name, w - 2, h - 2);
		engraving(g, name, x + 1, y + 1, w - 2, h - 2, at[0], at[1]);
	}

	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo here = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		PlayerFaceRenderer.draw(g, here != null ? here.getSkin() : mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(who)).playerSkin(), x, y, size);
	}

	/** Old paper, as large as wanted. */
	static void sheet(GuiGraphics g, int x, int y, int w, int h, int shift) { g.blit(RenderPipelines.GUI_TEXTURED, SHEET, x, y, 0, shift, w, h, 64, 64); }
}
