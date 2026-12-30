package dev.season.test.arena;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.arena.Arena;
import dev.season.arena.Mirror;
import dev.season.arena.Tournament;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A test as a list of steps. Minecraft runs all tests at the same time, but there is only one tournament at a time and everybody on the server is asked to join it, so these run one after the other.
 * After each of them everybody leaves, also when it went wrong.
 */
final class Script {
	/** Enough for all scripts together; each step has its own limit. */
	static final int LONG = 200_000;
	private static final Deque<Script> WAITING = new ArrayDeque<>();
	/** What the chat has said to everybody since this script began. */
	private static final List<String> CHAT = new ArrayList<>();
	private static Script now;
	private static boolean started;

	private record Step(String what, int ticks, BooleanSupplier done) {}

	final GameTestHelper t;
	final MinecraftServer server;
	private final Deque<Step> steps = new ArrayDeque<>();
	private final List<Friend> friends = new ArrayList<>();
	private int waited, busy;
	private boolean over;
	private String error;

	Script(GameTestHelper t) {
		this.t = t;
		server = t.getLevel().getServer();
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
	}

	static void init() {
		if (started) return;
		started = true;
		// After the arena's own tick, because the mod has registered that one before.
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
		ServerMessageEvents.GAME_MESSAGE.register((server, message, overlay) -> CHAT.add(message.getString()));
	}

	private static void tick() {
		if (now == null && (now = WAITING.poll()) == null) return;
		try {
			now.step();
			for (Friend f : now.friends) f.tick();
		} catch (Throwable e) {
			Season.LOG.error("A test of the arena went wrong", e);
			now.error = e instanceof GameTestException g ? g.getDescription().getString() : e.toString();
			now.steps.clear();
		}
		if (now.steps.isEmpty()) {
			for (Friend f : now.friends) try { f.loses(); } catch (RuntimeException e) { Season.LOG.error("Could not leave", e); if (now.error == null) now.error = e.toString(); }
			now.over = true;
			now = null;
		}
	}

	private void step() {
		if (busy >= 0) {
			// The last one may still be celebrating.
			if (Arena.running() != null || Arena.deciding()) { if (++busy > 8000) throw new IllegalStateException("The tournament of the test before does not end"); return; }
			busy = -1;
			CHAT.clear();
			// All these tests together take hours of play time, and a big game that starts by itself in the middle of another test would spoil it.
			Arena.notSoon(server);
		}
		if (Arena.waitsForLand()) land();
		while (!steps.isEmpty()) {
			Step s = steps.peek();
			if (!s.done.getAsBoolean()) {
				if (++waited > s.ticks) throw new IllegalStateException("Waited too long: " + s.what + phase());
				return;
			}
			steps.poll();
			waited = 0;
		}
	}
	/** This server does not wait between ticks: thousands of them are over in a second. Land is made and loaded next to it and needs real time. */
	private static void land() { try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
	/** The land around whoever joins has to be there first. */
	private boolean here(Friend f) { if (f.joins(server)) return true; land(); return false; }
	private static String phase() { return " (the tournament is " + (Arena.running() == null ? Arena.deciding() ? "being decided" : "not there" : Arena.running().phase()) + ")"; }

	// ---- for the tests

	Friend friend(String name, double x, double z) {
		Friend f = new Friend(name, t.absoluteVec(new Vec3(x, 1, z)));
		friends.add(f);
		return f;
	}
	Script run(Runnable what) { steps.add(new Step("", 0, () -> { what.run(); return true; })); return this; }
	Script until(String what, int ticks, BooleanSupplier done) { steps.add(new Step(what, ticks, done)); return this; }
	/** Lets some ticks go by. */
	Script idle(int ticks) { int[] n = { ticks }; return until("some ticks", ticks + 1, () -> n[0]-- <= 0); }
	Script joins(Friend... all) { for (Friend f : all) until(f.profile.name() + " joins", 4000, () -> here(f)).run(() -> f.settleDown(t.getLevel())); return this; }
	Script comesAgain(Friend f) { return until(f.profile.name() + " comes again", 4000, () -> here(f)); }
	/** A new player has only $100. */
	Script gets(Friend f, long money) { return run(() -> Money.earn(server, f.id(), money, Money.Source.GIFT, "Test")); }
	/** How often the chat has said exactly this. */
	long said(String line) { return CHAT.stream().filter(line::equals).count(); }
	/** The first one starts it, the others say yes. Goes on when everybody is inside and waits for the countdown. */
	Script play(String game, boolean own, long fee, Friend... all) {
		run(() -> {
			String why = Arena.start(all[0].p, game, own, fee);
			check(why.isEmpty(), "cannot start: " + why);
			for (Friend f : all) if (f != all[0]) Arena.press(f.p, dev.season.arena.Talk.Click.JOIN, f.id());
		});
		return until("everybody is inside", 12_000, () -> phaseIs(Tournament.Phase.COUNTDOWN)).run(() -> {
			for (Friend f : all) check(Arena.holds(f.p), f.profile.name() + " is not inside");
			// Whoever goes in is told by Minecraft at once where the border is, so it has to be right by now.
			Tournament now = Arena.running();
			var border = now.level().getWorldBorder();
			check(border.getSize() == now.radius() * 2 && Math.abs(border.getCenterX() - now.center().getX()) < 1 && Math.abs(border.getCenterZ() - now.center().getZ()) < 1, "the border is not around the land: " + border.getCenterX() + ", " + border.getCenterZ() + ", size " + border.getSize());
		});
	}
	/** The same for a game right where everybody is: nobody has to answer, it is announced five minutes before, and there is no countdown inside. */
	Script playHere(String game, Friend... all) { return run(() -> { String why = Arena.start(all[0].p, game, true, 0); check(why.isEmpty(), "cannot start: " + why); }).startsHere(all); }
	Script startsHere(Friend... all) {
		return until("everybody is in the copy of the world", 60_000, () -> phaseIs(Tournament.Phase.PLAY)).run(() -> { for (Friend f : all) check(Arena.holds(f.p) && Mirror.is(f.p.level()), f.profile.name() + " is not in the copy of the world"); });
	}
	/** People see and move something around them, as on every real server. The server for tests has no such distance. */
	Script sees() { return run(() -> { server.getPlayerList().setViewDistance(6); server.getPlayerList().setSimulationDistance(5); }); }
	Script starts() { return until("it starts", 400, () -> phaseIs(Tournament.Phase.PLAY)); }
	/** One tick more, because whoever came home is looked at after the steps of this tick. */
	Script ends() { return until("it is over", 600, () -> Arena.running() == null).idle(1); }
	void go() {
		WAITING.add(this);
		t.startSequence().thenWaitUntil(() -> t.assertTrue(over, Component.literal("not finished"))).thenExecute(() -> { if (error != null) t.fail(Component.literal(error)); }).thenSucceed();
	}

	static boolean phaseIs(Tournament.Phase phase) { return Arena.running() != null && Arena.running().phase() == phase; }
	void check(boolean ok, String what) { t.assertTrue(ok, Component.literal(what)); }
	void equal(Object is, Object wanted, String what) { check(is.equals(wanted), what + " is " + is + " and should be " + wanted); }

	/** Somebody hits so hard that it would kill. Returns whether it did anything. */
	static boolean kills(ServerPlayer by, ServerPlayer who) { return who.hurtServer(who.level(), who.level().damageSources().playerAttack(by), 1000); }
}
