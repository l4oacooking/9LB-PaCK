package dev.season.client.contests;

import dev.season.client.ui.Theme;
import dev.season.contests.Layout;
import dev.season.contests.Slide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.RenderPipelines;

/** A small copy of the screen in a menu. */
final class MenuCanvas extends Canvas {
	/** The picture is laid out for a wall this high and then made smaller. */
	private static final float HIGH = 64;
	/** The game takes whole pixels of a texture, so it gets a very fine one. */
	private static final int FINE = 4096, STEP = 256;
	private final GuiGraphics g;
	private final Slide s;
	private final int x, y, w, h;

	private MenuCanvas(GuiGraphics g, Slide s, int x, int y, int w, int h) { this.g = g; this.s = s; this.x = x; this.y = y; this.w = w; this.h = h; }

	/** With a golden rim around it. A null slide is a dark screen. */
	static void draw(GuiGraphics g, Slide s, int x, int y, int w, int h) {
		Theme.outline(g, x, y, w, h, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
		x++; y++; w -= 2; h -= 2;
		g.fill(x, y, x + w, y + h, 0xff0b080c);
		if (s == null || w < 8 || h < 8) return;
		Minecraft mc = Minecraft.getInstance();
		float k = h / HIGH;
		g.enableScissor(x, y, x + w, y + h);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		Scene.paint(new MenuCanvas(g, s, x, y, w, h), s, w / k, HIGH, mc.level == null ? 0 : mc.level.getGameTime() + (double) mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		g.pose().popMatrix();
		g.disableScissor();
	}

	private void at(float px, float py, float pw, float ph, Runnable what) {
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(pw / STEP, ph / STEP);
		what.run();
		g.pose().popMatrix();
	}

	@Override void image(String name, float px, float py, float pw, float ph, float u0, float v0, float u1, float v1, int color, int layer) {
		at(px, py, pw, ph, () -> g.blit(RenderPipelines.GUI_TEXTURED, WallCanvas.texture(name), 0, 0, u0 * FINE, v0 * FINE, STEP, STEP, Math.round((u1 - u0) * FINE), Math.round((v1 - v0) * FINE), FINE, FINE, color));
	}

	@Override void spun(String name, Layout.Box b, float angle, int color, int layer) {
		float size = (float) Math.hypot(b.w(), b.h());
		g.pose().pushMatrix();
		g.pose().translate(b.middleX(), b.middleY());
		g.pose().rotate(-angle);
		image(name, -size / 2, -size / 2, size, size, 0, 0, 1, 1, color, layer);
		g.pose().popMatrix();
	}

	@Override void line(String text, float px, float py, float height, int color, int layer) {
		var line = Theme.fit(text, 9999);
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(height / 8, height / 8);
		g.pose().translate(-Theme.font().width(line) / 2f, 0);
		g.drawString(Theme.font(), line, 0, 0, color, false);
		g.pose().popMatrix();
	}

	@Override void item(int which, float px, float py, float size, int layer) {
		if (which < 0 && LargeThing.draw(g, s.thing(), px, py, size, HIGH, new ScreenRectangle(x, y, w, h))) return;
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(size / 16, size / 16);
		g.renderFakeItem(which < 0 ? s.thing() : s.rows().get(which).thing(), -8, -8);
		g.pose().popMatrix();
	}

	@Override void tilted(float px, float py, float degrees, Runnable what) {
		g.pose().pushMatrix();
		g.pose().rotateAbout((float) Math.toRadians(degrees), px, py);
		what.run();
		g.pose().popMatrix();
	}
}
