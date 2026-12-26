package dev.season.missions;

import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.missions.Book.End;
import dev.season.missions.Book.Past;
import dev.season.missions.Rules.Now;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/** Hands out the secret missions, watches them, and pays. */
public final class Agency {
	static final String APP = "missions";
	private static final Map<UUID, Run> RUNS = new HashMap<>();
	/** Until when somebody's mission key rests after a wrong press. */
	private static final Map<UUID, Long> REST = new HashMap<>();
	/** The tick in which somebody has caught somebody or was caught. */
	private static final Map<UUID, Integer> CAUGHT = new HashMap<>();
	private static boolean loaded;

	private Agency() {}

	static void forget() { RUNS.clear(); REST.clear(); CAUGHT.clear(); loaded = false; }

	private static Map<UUID, Run> runs(MinecraftServer server) {
		if (!loaded) {
			loaded = true;
			RUNS.clear();
			for (Map.Entry<UUID, Book.Running> e : Book.running(server).entrySet()) {
				Run r = Run.load(e.getKey(), e.getValue());
				if (r != null) RUNS.put(e.getKey(), r); else Book.running(server, e.getKey(), null);
			}
		}
		return RUNS;
	}

	/** What somebody has to do at the moment, or null. */
	static Run of(MinecraftServer server, UUID player) { return runs(server).get(player); }

	private static void save(MinecraftServer server, Run r) { Book.running(server, r.me, r.save()); }

	// ---- every tick ----

	static void tick(MinecraftServer server) {
		int tick = server.getTickCount();
		if (tick % Rules.EVERY != 0) return;
		for (Run r : List.copyOf(runs(server).values())) step(server, r);
		if (tick % 100 == 0) give(server, server.overworld().getRandom());
		if (tick % 20 != 0) return;
		for (Run r : RUNS.values()) save(server, r);
		List<ServerPlayer> looking = Apps.viewers(server, APP);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Run r = RUNS.get(p.getUUID());
			if (looking.contains(p) || r != null && tick - r.moved < 60) show(p);
		}
	}

	/** Why the time of a mission stands still. Empty = it runs. */
	private static String waiting(MinecraftServer server, Run r, ServerPlayer me, ServerPlayer friend) {
		String name = Players.name(server, r.friend);
		// Nobody earns anything during a tournament, not even with something they have left somewhere before.
		if (me != null && Away.is(me)) return "The time stands still during a tournament.";
		// Something that was left somewhere can be found while its owner is offline, but not while nobody is there to find it.
		if (r.planted == null) {
			if (me == null) return "You are away.";
			if (me.isSpectator()) return "Spectators cannot do missions.";
		}
		if (r.kind.others > 1) return server.getPlayerList().getPlayers().stream().filter(p -> p != me && !Away.is(p)).count() < r.kind.others ? "Not enough friends are online. The time stands still." : "";
		if (friend == null) return name + " is offline. The time stands still.";
		return Away.is(friend) ? name + " is in a tournament. The time stands still." : "";
	}

	private static void step(MinecraftServer server, Run r) {
		if (Clock.now(server) - r.given > Rules.LONGEST) { finish(server, r, End.OFF, null); return; }
		ServerPlayer me = Players.online(server, r.me), friend = Players.online(server, r.friend);
		if (r.kind.home) {
			GlobalPos home = Homes.of(server, r.friend).orElse(null);
			ServerLevel there = r.planted == null ? null : server.getLevel(r.planted.dimension());
			if (home == null || r.planted != null && (there == null || !Checks.at(there, r.planted.pos(), r.friend))) { finish(server, r, End.OFF, null); return; }
		}
		String waiting = waiting(server, r, me, friend);
		boolean changed = !waiting.equals(r.waiting);
		r.waiting = waiting;
		if (changed && me != null) show(me);
		if (!waiting.isEmpty()) return;
		if (r.planted != null) {
			ServerLevel level = server.getLevel(r.planted.dimension());
			if (level.isLoaded(r.planted.pos()) && !Checks.stands(r, level, r.planted.pos())) {
				// With its owner beside it, it was probably them, and they may try again.
				boolean owner = me != null && me.level() == level && me.distanceToSqr(Vec3.atCenterOf(r.planted.pos())) < 64;
				if (!owner) { finish(server, r, End.LOST, null); return; }
				r.planted = null;
				r.touched.clear();
				r.base = -1;
				save(server, r);
				hint(me, false, "It has to stay there. Try again.");
				show(me);
				return;
			}
			r.stay -= Rules.EVERY;
			if (r.stay <= 0) finish(server, r, End.DONE, null);
			return;
		}
		r.left -= Rules.EVERY;
		if (r.left <= 0) { finish(server, r, End.LATE, null); return; }
		// Missions for two friends do not need the one friend.
		ServerPlayer about = friend != null ? friend : me;
		if (!me.isAlive() || !about.isAlive()) return;
		Now now = Checks.look(r, me, about);
		if (r.planted != null) { planted(server, r, me); return; }
		int before = r.progress;
		r.progress = Rules.progress(before, now, Rules.EVERY, Math.max(r.need(), 1));
		if (r.progress != before) r.moved = server.getTickCount();
		if (r.progress >= Math.max(r.need(), 1)) finish(server, r, End.DONE, null);
		else if (r.progress < before) show(me);
	}

	private static void planted(MinecraftServer server, Run r, ServerPlayer me) {
		save(server, r);
		hint(me, true, "Good. Now it has to stay there for " + Clock.text(r.stay) + ".");
		show(me);
	}

	// ---- giving them out ----

	static void give(MinecraftServer server, RandomSource random) {
		long now = Clock.now(server);
		if (Book.next(server) < 0) { Book.next(server, now + Rules.DAY); return; }
		if (now < Book.next(server)) return;
		List<ServerPlayer> here = server.getPlayerList().getPlayers().stream().filter(p -> p.isAlive() && !p.isSpectator() && !Away.is(p)).toList();
		// One that waits for somebody who has left does not keep the others from getting theirs.
		int n = Rules.give(here.size(), (int) runs(server).values().stream().filter(r -> r.waiting.isEmpty() && Players.online(server, r.me) != null).count());
		if (n > 1) n = 1 + random.nextInt(n);
		boolean any = false;
		List<ServerPlayer> free = new ArrayList<>(here.stream().filter(p -> !runs(server).containsKey(p.getUUID()) && Checks.awake(p)).toList());
		for (; n > 0 && !free.isEmpty(); n--) {
			double[] weights = free.stream().mapToDouble(p -> { List<Past> past = Book.page(server, p.getUUID()).past(); return Rules.playerWeight(now, past.isEmpty() ? -1 : past.getFirst().at()); }).toArray();
			any |= giveTo(server, free.remove(Rules.pick(weights, random.nextDouble())), here, random);
		}
		// Nothing was possible: look again in a minute.
		Book.next(server, any ? Rules.next(now, random.nextDouble()) : now + Rules.MINUTE);
	}

	private static boolean giveTo(MinecraftServer server, ServerPlayer me, List<ServerPlayer> here, RandomSource random) {
		record Choice(Kind kind, ServerPlayer friend, double weight) {}
		List<Choice> all = new ArrayList<>();
		for (Kind k : Kind.values()) {
			List<ServerPlayer> friends = here.stream().filter(p -> p != me && Checks.possible(server, k, me, p, here.size() - 1)).toList();
			for (ServerPlayer f : friends) all.add(new Choice(k, f, Rules.kindWeight(Book.page(server, me.getUUID()).ago(k)) / friends.size()));
		}
		int i = Rules.pick(all.stream().mapToDouble(Choice::weight).toArray(), random.nextDouble());
		if (i < 0) return false;
		start(me, all.get(i).kind, all.get(i).friend.getUUID());
		return true;
	}

	/** The mission somebody has at the moment, or null. */
	public static Kind kind(MinecraftServer server, UUID player) { Run r = of(server, player); return r == null ? null : r.kind; }
	/** Whether what belongs to their mission is in place and only has to stay there. */
	public static boolean planted(MinecraftServer server, UUID player) { Run r = of(server, player); return r != null && r.planted != null; }

	/** Gives this player a mission now. The one they had is over. */
	public static void start(ServerPlayer me, Kind kind, UUID friend) {
		MinecraftServer server = me.level().getServer();
		Run old = of(server, me.getUUID());
		if (old != null) finish(server, old, End.OFF, null);
		Run r = new Run(me.getUUID(), kind, friend, Clock.now(server));
		RUNS.put(r.me, r);
		save(server, r);
		if (kind == Kind.DUCK) Give.to(me, new ItemStack(Missions.DUCK));
		Notify.send(me, APP, "Secret mission, " + Money.text(kind.pay), kind.task(Players.name(server, friend)));
		show(me);
	}

	public static void refuse(ServerPlayer me) {
		Run r = of(me.level().getServer(), me.getUUID());
		if (r != null) finish(me.level().getServer(), r, End.REFUSED, null);
	}

	// ---- the end of one ----

	/** @param by who caught them, only for {@link End#BUSTED} */
	private static void finish(MinecraftServer server, Run r, End end, ServerPlayer by) {
		// First it is over, then the money, so that nothing is ever paid twice.
		RUNS.remove(r.me);
		Book.running(server, r.me, null);
		ServerPlayer me = Players.online(server, r.me);
		if (r.kind == Kind.BED && me != null && r.bedKnown) Checks.keepBed(r, me);
		String friend = Players.name(server, r.friend), mine = Players.name(server, r.me), task = r.kind.task(friend);
		Book.page(server, r.me, Book.page(server, r.me).with(new Past(r.kind.id(), friend, Clock.now(server), end, end == End.DONE ? r.kind.pay : 0, by == null ? "" : by.getGameProfile().name())));
		switch (end) {
			case DONE -> {
				long got = Money.earn(server, r.me, r.kind.pay, Money.Source.MISSION, "Secret mission: " + r.kind.title);
				Notify.send(server, r.me, APP, "Mission done, " + Money.text(got), r.kind.title + ". Nobody noticed." + (got < r.kind.pay ? " The rest went to your loan." : ""));
				if (r.kind.others == 1) Notify.send(server, r.friend, APP, "What was that?", r.kind.after(friend));
				else if (me != null) for (ServerPlayer p : me.level().players()) if (p != me && p.distanceToSqr(me) < 144) Notify.send(p, APP, "What was that?", r.kind.after(friend));
				if (r.kind.news()) News.publish(server, r.kind.headline(friend, mine), r.kind.story(friend, mine), Pictures.of(r.kind));
				if (me != null) hint(me, true, "Mission done, " + Money.text(got));
			}
			case BUSTED -> {
				String catcher = by.getGameProfile().name();
				CAUGHT.put(r.me, server.getTickCount());
				CAUGHT.put(by.getUUID(), server.getTickCount());
				long half = Rules.caughtPay(r.kind.pay), got = Money.earn(server, by.getUUID(), half, Money.Source.MISSION, "Caught " + mine + " on a mission");
				Book.page(server, by.getUUID(), Book.page(server, by.getUUID()).caughtOne(half));
				Notify.send(server, r.me, APP, "Busted!", catcher + " has caught you. The mission is over.");
				Notify.send(by, APP, "Caught " + mine + ", " + Money.text(got), "The secret mission was: " + task + (got < half ? " The rest went to your loan." : ""));
				if (!by.getUUID().equals(r.friend) && r.kind.others == 1) Notify.send(server, r.friend, APP, catcher + " has caught " + mine, "The secret mission was: " + task);
				if (r.kind.news()) News.publish(server, catcher + " catches " + mine, "\"" + task + "\" That was the secret mission. " + mine + " has nothing to say about it.", Pictures.of(r.kind));
				show(by);
			}
			case LATE -> Notify.send(server, r.me, APP, "Time is up", "The mission \"" + r.kind.title + "\" is over. The next one comes for sure.");
			case LOST -> Notify.send(server, r.me, APP, "It was found", "What you left at " + friend + "'s home is gone. The mission is over.");
			case OFF -> Notify.send(server, r.me, APP, "Mission called off", "\"" + r.kind.title + "\" cannot be done any more. That is not your fault.");
			case REFUSED -> {}
		}
		if (me != null) show(me);
	}

	// ---- the mission key ----

	/** Somebody pressed the key on a player or on a block. The one it is about is never told. */
	public static void press(ServerPlayer p, int entity, Optional<BlockPos> block) {
		if (Away.is(p) || !p.isAlive() || p.isSpectator()) return;
		MinecraftServer server = p.level().getServer();
		long rest = REST.getOrDefault(p.getUUID(), 0L) - Clock.now(server);
		if (entity >= 0) {
			if (!(p.level().getEntity(entity) instanceof ServerPlayer other) || other == p || other.isSpectator() || !other.isAlive() || Away.is(other) || !aims(p, other)) { hint(p, false, "Point at a player, not further than 6 blocks."); return; }
			judge(p, other, of(server, other.getUUID()), rest, p.distanceTo(other), Checks.at(p.level(), other.blockPosition(), p.getUUID()));
			return;
		}
		BlockPos pos = block.orElse(null);
		if (pos == null || !p.level().isLoaded(pos) || p.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > Rules.REACH + Rules.SLACK + 1) return;
		if (!Checks.suspicious(p.level(), pos)) { hint(p, false, "Point at a player, or at something that was left at your home."); return; }
		if (!Checks.at(p.level(), pos, p.getUUID())) { hint(p, false, "Only at your own home, near your home sign."); return; }
		judge(p, null, runs(server).values().stream().filter(r -> r.planted != null && !r.me.equals(p.getUUID()) && r.planted.dimension() == p.level().dimension() && same(p.level(), pos, r.planted.pos())).findFirst().orElse(null), rest, 0, true);
	}

	private static void judge(ServerPlayer p, ServerPlayer other, Run found, long rest, double far, boolean atHome) {
		MinecraftServer server = p.level().getServer();
		switch (Rules.press(rest, found != null, far, atHome)) {
			case RESTING -> hint(p, false, "The key rests for " + Clock.text(rest) + ".");
			case CAUGHT -> { hint(p, true, "Caught! " + Money.text(Rules.caughtPay(found.kind.pay)) + " for you."); finish(server, found, End.BUSTED, p); }
			case WRONG -> {
				int tick = server.getTickCount();
				// Being right a moment ago is not a wrong suspicion.
				if (Rules.justNow(CAUGHT.getOrDefault(p.getUUID(), -Rules.TWICE), tick)) return;
				// A thing at home does not tell whose it was, so there any catch of this moment will do.
				if (other != null ? Rules.justNow(CAUGHT.getOrDefault(other.getUUID(), -Rules.TWICE), tick) : CAUGHT.values().stream().anyMatch(c -> Rules.justNow(c, tick))) { hint(p, false, "Somebody was faster."); return; }
				long fine = Rules.fine(Money.balance(server, p.getUUID()));
				Money.spend(server, p.getUUID(), fine, "Wrong suspicion");
				REST.put(p.getUUID(), Clock.now(server) + Rules.REST);
				hint(p, false, "No mission here. That cost you " + Money.text(fine) + ".");
				show(p);
			}
			case NOTHING -> {}
		}
	}

	/** Both halves of a large chest are the same chest. */
	private static boolean same(ServerLevel level, BlockPos a, BlockPos b) {
		if (a.equals(b)) return true;
		BlockState s = level.getBlockState(b);
		return s.getBlock() instanceof ChestBlock && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE && ChestBlock.getConnectedBlockPos(b, s).equals(a);
	}

	/** Whether the server agrees that somebody points at the other one. A little generous, because both may be moving. */
	static boolean aims(ServerPlayer p, Entity other) {
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getViewVector(1).scale(Rules.REACH + Rules.SLACK));
		var box = other.getBoundingBox().inflate(.8);
		return (box.contains(eye) || box.clip(eye, end).isPresent()) && p.hasLineOfSight(other);
	}

	// ---- what the checks cannot see by themselves ----

	/** Somebody was hit by a snowball, or with something in the hand. */
	static void hit(ServerPlayer victim, Entity by, ItemStack with) {
		Run r = of(victim.level().getServer(), victim.getUUID());
		if (r == null || by == null || !r.friend.equals(by.getUUID()) || !r.waiting.isEmpty()) return;
		if (r.kind == Kind.SNOWBALL && (with.is(Items.SNOWBALL) || with.is(ItemTags.FISHES)) || r.kind == Kind.BOUQUET && with.is(ItemTags.FLOWERS)) r.hit = true;
	}

	static void duck(ServerPlayer p, BlockPos pos) {
		MinecraftServer server = p.level().getServer();
		Run r = of(server, p.getUUID());
		if (r == null || r.kind != Kind.DUCK || r.planted != null || Away.is(p)) return;
		if (!Checks.at(p.level(), pos, r.friend)) { hint(p, false, "Too far away from " + Players.name(server, r.friend) + "'s home sign."); return; }
		r.plant(p.level(), pos);
		planted(server, r, p);
	}

	// ---- telling the players' games ----

	/** A line at the bottom of the screen that only this player sees. */
	static void hint(ServerPlayer p, boolean good, String text) { Net.send(p, new MissionsNet.Hint(good, text)); }

	static void show(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Run r = of(server, p.getUUID());
		Book.Page page = Book.page(server, p.getUUID());
		Optional<MissionsNet.Task> task = r == null ? Optional.empty() : Optional.of(new MissionsNet.Task(r.kind.id(), r.friend, Players.name(server, r.friend), r.left, r.progress, r.need(), r.planted != null, r.stay, r.waiting));
		Net.send(p, new MissionsNet.State(task, page.past(), page.done(), page.busted(), page.caught(), page.earned(), (int) Math.max(0, REST.getOrDefault(p.getUUID(), 0L) - Clock.now(server)), Clock.now(server)));
	}
}
