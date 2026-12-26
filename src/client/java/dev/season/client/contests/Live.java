package dev.season.client.contests;

import dev.season.client.ClientNet;
import dev.season.client.ui.SeasonScreen;
import dev.season.contests.Msg;
import dev.season.contests.Script.Beat;
import dev.season.contests.Stages;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ResolvableProfile;

/** What the server has told about contests, and the clock that keeps counting in between. */
final class Live {
	/** A menu that wants to know when something has changed. */
	interface Watcher { void changed(); }

	private static final Msg.State NOTHING = new Msg.State(List.of(), List.of(), List.of(), List.of(), 0);
	static Msg.State state = NOTHING;
	private static long ticks, since;
	/** The vote that has opened by itself last: once is enough. */
	private static long opened = -1;
	/** So many ticks somebody must stand or sit still before the vote opens by itself. Whoever only runs past the hall, builds or fights is left alone. */
	private static final int CALM = 25;
	private static int calm;

	private Live() {}

	static void set(Msg.State s) {
		state = s;
		since = ticks;
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof Watcher w) w.changed();
		votes();
	}
	static void clear() { state = NOTHING; opened = -1; calm = 0; }
	static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.isPaused()) return;
		ticks++;
		calm = mc.player == null || mc.player.hurtTime > 0 || mc.player.isUsingItem() || Stream.of(mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump, mc.options.keyAttack, mc.options.keyUse).anyMatch(KeyMapping::isDown) ? 0 : calm + 1;
		votes();
	}

	/** Whoever sits in the hall gets the vote without looking for it, as soon as no other menu is open. */
	private static void votes() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null || mc.player == null || calm < CALM) return;
		for (Msg.View v : state.contests()) {
			long key = v.id() * 1_000_000_000L + v.stamp();
			if (v.mayVote() != 1 || key == opened) continue;
			opened = key;
			mc.setScreen(new VoteScreen(v.id(), null));
			return;
		}
	}
	/** Opened by hand, so it need not open by itself again. */
	static void seen(Msg.View v) { opened = v.id() * 1_000_000_000L + v.stamp(); }

	static Msg.View get(int id) { return state.contests().stream().filter(v -> v.id() == id).findFirst().orElse(null); }
	/** Ticks until this moment of the show ends by itself. */
	static int left(Msg.View v) { return (int) Math.max(0, v.left() - (ticks - since)); }
	static int badge() { return (int) state.contests().stream().filter(v -> v.mayVote() == 1).count(); }

	static UUID me() { Minecraft mc = Minecraft.getInstance(); return mc.player == null ? new UUID(0, 0) : mc.player.getUUID(); }
	static boolean host(Msg.View v) { return v.host().equals(me()); }

	static void act(Msg.View v, Msg.Act what) { ClientNet.send(new Msg.Do(v.id(), what)); }
	static void act(Msg.View v, Msg.Act what, int number, String text) { ClientNet.send(new Msg.Do(v.id(), what, number, text)); }
	static void act(Msg.View v, Msg.Act what, UUID singer) { ClientNet.send(new Msg.Do(v.id(), what, singer)); }
	/** How far a stage is from the player, in blocks; -1 = in another world. */
	private static long blocks(GlobalPos stage) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null || stage.dimension() != mc.player.level().dimension() ? -1 : Math.round(Math.sqrt(stage.pos().distSqr(mc.player.blockPosition())));
	}
	static boolean hall(GlobalPos stage) { long n = blocks(stage); return n >= 0 && n <= Stages.HALL; }
	static String far(GlobalPos stage) { long n = blocks(stage); return n < 0 ? "In another world" : n + (n == 1 ? " block away" : " blocks away"); }
	/** For somebody who wants to go there. */
	static String way(GlobalPos stage) { return hall(stage) ? "You are in the hall" : "At " + stage.pos().getX() + ", " + stage.pos().getZ() + ": " + far(stage).toLowerCase(java.util.Locale.ROOT); }

	/** The host's large button. */
	static void next(Msg.View v) { act(v, v.beat() == Beat.PREPARE ? Msg.Act.START : Msg.Act.NEXT, v.stamp(), ""); }

	/** In the open menu if there is one, else above the hotbar. */
	static void say(String text, boolean bad) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof SeasonScreen s) s.say(text, bad);
		else if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
	}

	/** Somebody's face, also if they are not here. */
	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo here = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		PlayerFaceRenderer.draw(g, (here != null ? here.getSkin() : mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(who)).playerSkin()).body().texturePath(), x, y, size, true, false, -1);
	}
}
