package dev.season.client.races;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.races.Heats;
import dev.season.races.Races;
import dev.season.races.RacesNet;
import dev.season.races.RacesNet.Do;
import dev.season.races.RacesNet.Hud;
import dev.season.races.RacesNet.Phase;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.Util;

public final class RacesClient implements ClientModInitializer {
	/** How long the key for "back to the last checkpoint" is held to give up. */
	static final int GIVE_UP = 30;

	static Hud hud = Hud.OFF;
	/** When {@link #hud} came, and when the difference to the own best time last changed. */
	static long hudAt, apartAt, goAt;
	static List<RacesNet.Card> cards = List.of();
	static boolean known;
	/** How long the key is held already, in ticks. */
	static int held;
	private static RacesNet.Result waiting;
	private static long waitingSince;

	static void picture(GuiGraphics g, String name, int x, int y, int w, int h) { g.blit(RenderPipelines.GUI_TEXTURED, Season.id("textures/gui/races/" + name + ".png"), x, y, 0, 0, w, h, w, h); }

	static void face(GuiGraphics g, UUID player, int x, int y, int size) {
		var net = Minecraft.getInstance().getConnection();
		PlayerInfo info = net == null ? null : net.getPlayerInfo(player);
		PlayerFaceRenderer.draw(g, info == null ? DefaultPlayerSkin.get(player) : info.getSkin(), x, y, size);
	}

	/** The clock of the race now. Between two messages it goes on here, but never far, in case the server hangs. */
	static int ticks() {
		int since = (int) Math.min(60, (Util.getMillis() - hudAt) / 50);
		return hud.phase() == Phase.RUN ? hud.ticks() + since : Math.max(0, hud.ticks() - since);
	}

	static boolean racing() { return hud.phase() == Phase.COUNT || hud.phase() == Phase.RUN; }

	@Override public void onInitializeClient() {
		PhoneApps.add("races", "Races", Season.id("textures/gui/app/races.png"), 65, RacesApp::new);
		BlockEntityRendererRegistry.register(Races.BOARD_ENTITY, context -> new BoardRenderer());
		Heats.here = RacesClient::racing;
		ClientNet.on(Hud.TYPE, RacesClient::show);
		ClientNet.on(RacesNet.Cards.TYPE, m -> { cards = m.all(); known = true; if (Minecraft.getInstance().screen instanceof RacesApp s) s.changed(); });
		ClientNet.on(RacesNet.View.TYPE, m -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.screen instanceof StartScreen s && s.shows(m.track())) s.set(m); else if (m.open()) mc.setScreen(new StartScreen(m, mc.screen instanceof RacesApp s ? s : null));
		});
		ClientNet.on(RacesNet.Settings.TYPE, m -> {
			Minecraft mc = Minecraft.getInstance();
			if (m.gone()) { if (mc.screen instanceof BookScreen || mc.screen instanceof StartScreen) mc.screen.onClose(); }
			else if (mc.screen instanceof BookScreen s) s.set(m); else if (m.open()) mc.setScreen(new BookScreen(m));
		});
		ClientNet.on(RacesNet.Result.TYPE, m -> { waiting = m; waitingSince = Util.getMillis(); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { hud = Hud.OFF; cards = List.of(); known = false; waiting = null; held = 0; }));
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Season.id("races"), (g, delta) -> RaceHud.draw(g, delta.getGameTimeDeltaPartialTick(false)));
		ClientTickEvents.START_CLIENT_TICK.register(RacesClient::tick);
	}

	private static void show(Hud m) {
		if (m.phase() != hud.phase()) {
			if (hud.phase() == Phase.COUNT) {
				// Whoever has kept the key down runs off right now, without pressing it again.
				if (Minecraft.getInstance().screen == null) KeyMapping.setAll();
				if (m.phase() == Phase.RUN) goAt = Util.getMillis();
			}
			// A menu that is still open would be in the way.
			if (m.phase() == Phase.COUNT && (Minecraft.getInstance().screen instanceof StartScreen || Minecraft.getInstance().screen instanceof RacesApp)) Minecraft.getInstance().setScreen(null);
		}
		if (m.passed() != hud.passed()) apartAt = Util.getMillis();
		hud = m;
		hudAt = Util.getMillis();
		if (Minecraft.getInstance().screen instanceof StartScreen s) s.changed();
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		// The result does not push itself in front of a menu somebody is just using, and is not worth it any more after a while.
		if (waiting != null && Util.getMillis() - waitingSince > 30_000) waiting = null;
		if (waiting != null && mc.screen == null && mc.player.isAlive() && !racing()) { mc.setScreen(new ResultScreen(waiting)); waiting = null; }
		if (!racing()) { held = 0; return; }
		if (hud.phase() == Phase.COUNT) for (KeyMapping k : List.of(mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump, mc.options.keySprint)) k.setDown(false);
		// The key that swaps the hands has nothing to do during a race, so it is the way back. This runs before the game itself looks at it.
		KeyMapping k = mc.options.keySwapOffhand;
		boolean pressed = false;
		while (k.consumeClick()) pressed = true;
		if (mc.screen != null || !k.isDown()) { if (pressed && mc.screen == null) back(); held = 0; return; }
		if (held == 0) back();
		if (++held == GIVE_UP) ClientNet.send(new RacesNet.Act(Do.GIVE_UP));
	}

	private static void back() { if (hud.phase() == Phase.RUN) ClientNet.send(new RacesNet.Act(Do.BACK)); }
}
