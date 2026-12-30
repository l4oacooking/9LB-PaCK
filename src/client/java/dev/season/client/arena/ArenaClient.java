package dev.season.client.arena;

import dev.season.Season;
import dev.season.arena.Talk;
import dev.season.arena.Wings;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

public final class ArenaClient implements ClientModInitializer {
	/** Ticks the player has been standing still with free hands. */
	private static int calm;
	/** The window opens by itself only once for each tournament. */
	private static boolean asked;
	/** The jump key was down a tick ago. */
	private static boolean jumped;

	@Override public void onInitializeClient() {
		PhoneApps.add("tournaments", "Tournaments", Season.id("textures/gui/app/tournaments.png"), 60, TournamentsScreen::new, () -> Live.call.stage() == Talk.Stage.ASK && Live.call.mine() == 0 ? 1 : 0);
		ClientNet.on(Talk.State.TYPE, m -> { Live.state = m; changed(); });
		ClientNet.on(Talk.Call.TYPE, m -> {
			// A small game may take the place of a big one that was announced, without a moment in between.
			boolean fresh = m.stage() == Talk.Stage.ASK && (Live.call.stage() != Talk.Stage.ASK || Live.call.byItself() != m.byItself());
			Live.call = m;
			Live.callAt = Util.getMillis();
			if (fresh) asked = false;
			changed();
		});
		ClientNet.on(Talk.Inside.TYPE, m -> {
			if (m.role() == Talk.Role.NONE) { Live.board = java.util.List.of(); Live.point = Talk.Point.NONE; Live.title = null; }
			Live.inside = m;
			Live.insideAt = Util.getMillis();
			changed();
		});
		ClientNet.on(Talk.Board.TYPE, m -> Live.board = m.lines());
		ClientNet.on(Talk.Point.TYPE, m -> Live.point = m);
		ClientNet.on(Talk.Title.TYPE, m -> { Live.title = m; Live.titleAt = Util.getMillis(); });
		ClientNet.on(Talk.Wings.TYPE, m -> Live.clipped = m.clipped());
		// The same as on the server, or the player would go up for a moment and be pulled back.
		EntityElytraEvents.ALLOW.register(e -> !Live.clipped || !(e instanceof LocalPlayer));
		ClientNet.on(Talk.Answer.TYPE, m -> { if (Minecraft.getInstance().screen instanceof TournamentsScreen s) s.answer(m.why()); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Live::reset));
		// Below the notifications that slide in at the top.
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Season.id("arena"), (g, delta) -> Hud.draw(g, delta.getGameTimeDeltaPartialTick(false)));
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, bars -> (g, delta) -> Hud.bars(g, () -> bars.render(g, delta)));
		ClientTickEvents.END_CLIENT_TICK.register(ArenaClient::tick);
		ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
			if (Live.inside.role() != Talk.Role.WATCHES || !player.isSpectator()) return false;
			if (clicks > 0) Hud.next();
			return true;
		});
	}

	/** True for the player at this PC during the countdown. */
	public static boolean waits(net.minecraft.world.entity.player.Player p) { return Live.frozen() && p == Minecraft.getInstance().player; }

	private static void changed() {
		if (Minecraft.getInstance().screen instanceof TournamentsScreen s) s.changed();
		if (Minecraft.getInstance().screen instanceof JoinScreen s) s.changed();
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null) { calm = 0; return; }
		boolean jumps = p.input.keyPresses.jump();
		if (Live.clipped && jumps && !jumped && !p.onGround() && !p.isInWater() && !p.isPassenger() && Wings.wears(p)) mc.gui.setOverlayMessage(Component.literal(Wings.ELYTRA), false);
		jumped = jumps;
		if (Live.call.stage() != Talk.Stage.ASK || Live.call.mine() != 0 || asked) return;
		// Never in the middle of a fight, a jump or a menu. Until then the card at the side shows it.
		boolean free = mc.screen == null && p.onGround() && p.hurtTime == 0 && !p.isUsingItem() && !p.swinging && p.getDeltaMovement().horizontalDistanceSqr() < 1e-3;
		calm = free ? calm + 1 : 0;
		if (calm >= 15) { asked = true; mc.setScreen(new JoinScreen()); }
	}
}
