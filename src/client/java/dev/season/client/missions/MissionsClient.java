package dev.season.client.missions;

import com.mojang.blaze3d.platform.InputConstants;
import dev.season.Season;
import dev.season.api.Clock;
import dev.season.client.ClientNet;
import dev.season.client.SeasonClient;
import dev.season.client.phone.PhoneApps;
import dev.season.client.ui.SeasonScreen;
import dev.season.client.ui.Theme;
import dev.season.missions.Kind;
import dev.season.missions.Missions;
import dev.season.missions.MissionsNet;
import dev.season.missions.Rules;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MissionsClient implements ClientModInitializer {
	static final MissionsNet.State NOTHING = new MissionsNet.State(Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0);
	static final MissionsNet.Map EMPTY = new MissionsNet.Map(List.of(), Optional.empty(), "");
	private static final long SHOWN = 4000;

	static MissionsNet.State state = NOTHING;
	static MissionsNet.Map map = EMPTY;
	static KeyMapping key;
	private static MissionsNet.Hint hint;
	private static long hintAt, movedAt;
	/** How many ticks of play the key still rests, counted down here between two messages. */
	private static long restUntil;

	static Identifier picture(String name) { return Season.id("textures/gui/missions/" + name + ".png"); }

	static void picture(GuiGraphics g, String name, int x, int y, int w, int h) { g.blit(RenderPipelines.GUI_TEXTURED, picture(name), x, y, 0, 0, w, h, w, h); }

	static void face(GuiGraphics g, UUID player, int x, int y, int size) {
		var net = Minecraft.getInstance().getConnection();
		PlayerInfo info = net == null ? null : net.getPlayerInfo(player);
		PlayerFaceRenderer.draw(g, info == null ? DefaultPlayerSkin.get(player) : info.getSkin(), x, y, size);
	}

	/** Seconds the key still rests after a wrong press. */
	static long rests() { return Math.max(0, (restUntil - Util.getMillis() + 999) / 1000); }

	@Override public void onInitializeClient() {
		key = SeasonClient.key("missions_catch", InputConstants.KEY_B);
		PhoneApps.add("missions", "Missions", Season.id("textures/gui/app/missions.png"), 40, MissionsScreen::new, () -> state.task().isPresent() ? 1 : 0);
		PhoneApps.add("home", "Home", Season.id("textures/gui/app/home.png"), 110, HomesScreen::new);
		BlockEntityRendererRegistry.register(Missions.PLATE, context -> new PlateRenderer());
		Missions.openPlate = plate -> Minecraft.getInstance().setScreen(plate.getBlockState().is(Missions.HOME_SIGN) ? new HomeSignScreen(plate) : new TownStoneScreen(plate));
		ClientNet.on(MissionsNet.State.TYPE, m -> {
			if (m.task().isPresent() && state.task().isPresent() && m.task().get().kind().equals(state.task().get().kind()) && m.task().get().progress() > state.task().get().progress()) movedAt = Util.getMillis();
			state = m;
			restUntil = Util.getMillis() + m.rest() * 50L;
			if (Minecraft.getInstance().screen instanceof MissionsScreen s) s.changed();
		});
		ClientNet.on(MissionsNet.Hint.TYPE, m -> {
			// An open menu would hide the line above the hotbar.
			if (Minecraft.getInstance().screen instanceof SeasonScreen s) s.say(m.text(), !m.good()); else { hint = m; hintAt = Util.getMillis(); }
		});
		ClientNet.on(MissionsNet.Map.TYPE, m -> { map = m; if (Minecraft.getInstance().screen instanceof HomesScreen s) s.changed(); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { state = NOTHING; map = EMPTY; hint = null; movedAt = 0; restUntil = 0; Edge.stop(); }));
		HudElementRegistry.addLast(Season.id("missions"), (g, delta) -> hud(g));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (key.consumeClick()) if (mc.screen == null && mc.player != null && !mc.player.isSpectator()) press(mc);
			Edge.tick(mc);
		});
	}

	/** Asks the server about whatever is in front of the eyes. Players count even behind a flower; a wall hides them. */
	private static void press(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition(), way = mc.player.getViewVector(1).scale(Rules.REACH);
		HitResult wall = mc.player.pick(Rules.REACH, 1, false);
		double far = wall.getType() == HitResult.Type.MISS ? Rules.REACH * Rules.REACH : wall.getLocation().distanceToSqr(eye);
		EntityHitResult who = ProjectileUtil.getEntityHitResult(mc.player, eye, eye.add(way), mc.player.getBoundingBox().expandTowards(way).inflate(1), e -> e instanceof Player && !e.isSpectator(), far);
		if (who != null) ClientNet.send(new MissionsNet.Press(who.getEntity().getId(), Optional.empty()));
		else if (wall instanceof BlockHitResult block && wall.getType() == HitResult.Type.BLOCK) ClientNet.send(new MissionsNet.Press(-1, Optional.of(block.getBlockPos())));
		else { hint = new MissionsNet.Hint(false, "Point at a player, not further than 6 blocks."); hintAt = Util.getMillis(); }
	}

	/** What only this player sees: a short answer above the hotbar, and in the corner how far a mission is while it is being done. */
	private static void hud(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null) return;
		long t = Util.getMillis();
		if (hint != null && t - hintAt < SHOWN) {
			int w = Math.min(g.guiWidth() - 12, Theme.font().width(hint.text()) + 27), x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 76;
			Theme.chip(g, x, y, w, 17, hint.good() ? Theme.BRASS : 0xff8a4030);
			Theme.chip(g, x + 1, y + 1, w - 2, 15, Theme.SCREEN);
			picture(g, "eye", x + 5, y + 3, 11, 11);
			Theme.text(g, hint.text(), x + 20, y + 5, w - 25, Theme.TEXT);
		}
		MissionsNet.Task task = state.task().orElse(null);
		if (task == null || task.need() <= 0 || t - movedAt > 2500 || mc.screen != null) return;
		int w = 92, x = 5, y = g.guiHeight() - 27;
		Theme.chip(g, x, y, w, 21, Theme.BRASS_DARK);
		Theme.chip(g, x + 1, y + 1, w - 2, 19, Theme.SCREEN);
		picture(g, "eye", x + 5, y + 5, 11, 11);
		Theme.text(g, progress(task), x + 20, y + 4, w - 24, Theme.TEXT);
		Theme.bar(g, x + 20, y + 14, w - 26, 3, (double) task.progress() / task.need(), Theme.AMBER);
	}

	/** "12 of 30 s", or "80 of 150" for the walk, where the task itself says that it is blocks. */
	static String progress(MissionsNet.Task t) {
		if (Kind.of(t.kind()) == Kind.FOLLOW) return t.progress() + " of " + t.need();
		return t.progress() / Clock.SECOND + " of " + t.need() / Clock.SECOND + " s";
	}
}
