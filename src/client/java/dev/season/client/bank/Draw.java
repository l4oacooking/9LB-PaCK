package dev.season.client.bank;

import dev.season.Season;
import dev.season.bank.Curve;
import dev.season.client.ui.Theme;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/** Things both menus of the bank draw. */
final class Draw {
	static final Identifier COIN = Season.id("textures/gui/bank/coin.png"), TRAY = Season.id("textures/gui/bank/tray.png");
	/** A second click this soon after the first belongs to it: it may not answer "Are you sure?" or press what has just appeared there. */
	static final int DOUBLE = 400;
	private static final Map<Item, ItemStack> STACKS = new HashMap<>();

	private Draw() {}

	static ItemStack stack(Item item) { return STACKS.computeIfAbsent(item, ItemStack::new); }
	static void item(GuiGraphics g, Item item, int x, int y) { g.renderFakeItem(stack(item), x, y); }

	/** An item twice as big, on a tray of green felt. 40x40. */
	static void tray(GuiGraphics g, Item item, int x, int y) {
		g.blit(RenderPipelines.GUI_TEXTURED, TRAY, x, y, 0, 0, 40, 40, 40, 40);
		g.pose().pushMatrix();
		g.pose().translate(x + 4, y + 4);
		g.pose().scale(2, 2);
		item(g, item, 0, 0);
		g.pose().popMatrix();
	}

	static void coin(GuiGraphics g, int x, int y, int size) { g.blit(RenderPipelines.GUI_TEXTURED, COIN, x, y, 0, 0, size, size, 16, 16, 16, 16); }

	/** Also for friends who are offline: their skin is looked up once. */
	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		PlayerSkin skin = info != null ? info.getSkin() : mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(who)).playerSkin();
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xff0d0906);
		PlayerFaceRenderer.draw(g, skin, x, y, size);
	}

	/** Green at the usual price and above, then amber, then red. */
	static int color(double part) { return part > 1.01 ? Theme.BRASS_LIGHT : part >= .85 ? Theme.GREEN : part >= .5 ? Theme.AMBER : Theme.RED; }
	static String percent(double part) { return Math.round(part * 100) + "%"; }

	/** The price of the last 5 game days as a filled line. {@code curve} in hundredths of the usual price; {@code most} = the value at the top. */
	static void history(GuiGraphics g, byte[] curve, int x, int y, int w, int h, double most, int color) { area(g, x, y, w, h, most, i -> at(curve, i), i -> color, i -> color & 0xffffff | 0x38000000); }

	/** Between two points of the curve in a straight line. {@code i} from 0 to 1. */
	static double at(byte[] curve, double i) {
		if (curve.length < 2) return 1;
		double p = Math.clamp(i, 0, 1) * (curve.length - 1);
		int a = Math.min((int) p, curve.length - 2);
		return ((curve[a] & 255) + ((curve[a + 1] & 255) - (curve[a] & 255)) * (p - a)) / 100;
	}

	/** A filled line over the whole width: {@code value} gets 0 to 1 from left to right. */
	static void area(GuiGraphics g, int x, int y, int w, int h, double most, DoubleUnaryOperator value, java.util.function.DoubleToIntFunction line, java.util.function.DoubleToIntFunction fill) {
		int before = -1;
		for (int c = 0; c < w; c++) {
			double i = w < 2 ? 0 : (double) c / (w - 1);
			int top = y + h - 1 - (int) Math.round((h - 1) * Math.clamp(value.applyAsDouble(i) / most, 0, 1));
			if (before < 0) before = top;
			g.fill(x + c, top, x + c + 1, y + h, fill.applyAsInt(i));
			// The line has no holes where it is steep.
			g.fill(x + c, Math.min(top, before + (before < top ? 1 : 0)), x + c + 1, Math.max(top, before - 1) + 1, line.applyAsInt(i));
			before = top;
		}
	}

	/** Dots, for a level to compare with. */
	static void dots(GuiGraphics g, int x, int y, int w, int color) { for (int i = 0; i < w; i += 4) g.fill(x + i, y, Math.min(x + w, x + i + 2), y + 1, color); }

	static long micros(double dollars) { return Math.round(dollars * Curve.DOLLAR); }
}
