package dev.season.client.look;

import dev.season.Season;
import dev.season.client.ui.Theme;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

/**
 * The start screen: a panel on the left with the name, big rows and a small line at the bottom, so that the market behind it can be seen.
 * Minecraft and the other mods make their buttons as always. They are only put elsewhere; a big row presses the button it stands for. So nothing is lost if a mod adds one.
 */
public final class StartScreen implements ClientModInitializer {
	/** Width of the panel, its walnut border, and how far the rows are from it. */
	private static final int W = 204, EDGE = 8, PAD = 6, LOGO_W = 178, LOGO_H = 33;
	private static final Identifier LOGO = Season.id("textures/gui/look/logo.png");

	/** What one row says. {@code main} is the one in brass. */
	record Kind(int order, String icon, String about, boolean main) {}
	private static final Map<String, Kind> KINDS = Map.of(
		"menu.multiplayer", new Kind(0, "friends", "Play with the others", true),
		"menu.singleplayer", new Kind(1, "world", "Worlds of your own", false),
		"modmenu.title", new Kind(2, "mods", "All that is in this pack", false),
		"menu.options", new Kind(9, "options", "Video, sound, controls", false));

	private static Screen screen;
	private static int x, y, h;
	/** Where everything belongs once the panel has slid in. */
	private static final Map<AbstractWidget, Integer> HOME = new LinkedHashMap<>();

	@Override public void onInitializeClient() {
		// After the other mods, so that their buttons are there already.
		Identifier last = Season.id("look");
		ScreenEvents.AFTER_INIT.addPhaseOrdering(Event.DEFAULT_PHASE, last);
		ScreenEvents.AFTER_INIT.register(last, (mc, s, w, h) -> { if (s instanceof TitleScreen) arrange(s, w, h); });
	}

	public static boolean ours(Object s) { return s == screen; }

	private static String key(AbstractWidget b) {
		if (b.getClass().getName().startsWith("com.terraformersmc.modmenu")) return "modmenu.title";
		return b.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static void arrange(Screen s, int width, int height) {
		List<AbstractWidget> all = Screens.getButtons(s);
		List<Row> rows = new ArrayList<>();
		List<AbstractWidget> small = new ArrayList<>(), wide = new ArrayList<>();
		for (AbstractWidget b : List.copyOf(all)) {
			// Only what stands in the middle, like Minecraft's own. The rights at the bottom and what mods put into a corner stay there.
			boolean middle = Math.abs(b.getX() + b.getWidth() / 2 - width / 2) < 140 && b.getY() >= height / 4 + 30 && b.getY() < height - 14;
			if (!middle || !b.visible) continue;
			String key = key(b);
			if (b.getWidth() <= 24) small.add(b);
			else if (key.equals("menu.online") || key.equals("menu.quit")) wide.add(b);
			else if (b instanceof AbstractButton button) rows.add(new Row(button, KINDS.getOrDefault(key, new Kind(5, "mods", "", false))));
		}
		screen = null;
		HOME.clear();
		if (rows.isEmpty()) return;
		screen = s;
		rows.sort(java.util.Comparator.comparingInt(r -> r.order));

		int head = EDGE + PAD + LOGO_H + 16, foot = 20 + PAD + EDGE, room = height - 24 - head - foot - 4;
		int step = Math.clamp(room / rows.size(), 16, 33);
		h = head + rows.size() * step + 4 + foot;
		x = Math.clamp(width / 14, 6, 48);
		y = Math.max(4, (height - 14 - h) / 2);

		int left = x + EDGE + PAD, inner = W - 2 * (EDGE + PAD), at = y + head;
		for (Row r : rows) {
			all.remove(r.from);
			r.setRectangle(inner, step - 3, left, at);
			HOME.put(r, left);
			at += step;
		}
		// The rows come first, for those who walk through the menu with the keyboard.
		for (int i = 0; i < rows.size(); i++) all.add(i, rows.get(i));
		at += 4;
		int from = left;
		for (AbstractWidget b : small) { b.setPosition(from, at); HOME.put(b, from); from += b.getWidth() + 3; }
		wide.sort(java.util.Comparator.comparing(b -> key(b).equals("menu.quit")));
		int each = wide.isEmpty() ? 0 : (left + inner - from - 3 * (wide.size() - 1)) / wide.size();
		for (AbstractWidget b : wide) {
			if (key(b).equals("menu.online")) b.setMessage(Component.literal("Realms"));
			// The last one ends exactly where the rows end.
			b.setRectangle(b == wide.getLast() ? left + inner - from : each, 20, from, at);
			HOME.put(b, from);
			from += each + 3;
		}
	}

	/** Slides in from the left while Minecraft fades its buttons in at the start of the game. */
	public static void panel(Screen s, GuiGraphics g) {
		if (!ours(s)) return;
		float shown = 1;
		for (AbstractWidget w : HOME.keySet()) shown = Math.min(shown, w.getAlpha());
		int off = -Math.round((1 - shown) * (1 - shown) * (1 - shown) * (x + W + 8));
		HOME.forEach((w, home) -> w.setX(home + off));
		int px = x + off, middle = px + W / 2;
		Theme.body(g, px, y, W, h, EDGE);
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, middle - LOGO_W / 2, y + EDGE + PAD - 1, 0, 0, LOGO_W, LOGO_H, LOGO_W, LOGO_H);
		int line = y + EDGE + PAD + LOGO_H + 2, half = Theme.font().width("by L4oa") / 2 + 6;
		Theme.textCenter(g, "by L4oa", middle, line, 100, Theme.BRASS_LIGHT);
		g.fill(px + EDGE + PAD, line + 4, middle - half, line + 5, Theme.BRASS_DARK);
		g.fill(middle + half, line + 4, px + W - EDGE - PAD, line + 5, Theme.BRASS_DARK);
	}

	/** Minecraft draws the yellow line 123 right of the middle and 69 below the top. Here it hangs in the sky beside the panel. */
	public static void splash(GuiGraphics g, int width, Runnable draw) {
		int free = width - x - W;
		float size = Math.min(1, free / 200f);
		g.pose().pushMatrix();
		g.pose().translate(x + W + free / 2f, y + 34);
		g.pose().scale(size, size);
		g.pose().translate(-(width / 2f + 123), -69);
		draw.run();
		g.pose().popMatrix();
	}
}
