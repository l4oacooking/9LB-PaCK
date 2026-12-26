package dev.season.races;

import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Fights;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.races.RacesNet.Hud;
import dev.season.races.RacesNet.Phase;
import dev.season.races.Route.Plate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One race on one track, from the moment somebody presses the button until the last one is done. Everything is timed in ticks of the server, the same for all. */
final class Heat {
	private enum Stage { GATHER, COUNT, RUN, OVER }

	/** How long others can join, how long the countdown is, and how long the slower ones have at least once the winner is there. */
	private static final int GATHER = 15 * 20, COUNT = 70, AFTER = 60 * 20, LONGEST = 45 * 60 * 20;
	/** Whoever stands this close to the start is in a free race, and whoever goes this far away is not any more. */
	private static final double NEAR = 5, AROUND = 14;
	/** Until somebody's own game knows that they are back at a plate it still tells where they were before. */
	private static final int CALM = 10;
	private static final List<EntityType<? extends AbstractBoat>> BOATS = List.of(EntityType.CHERRY_BOAT, EntityType.OAK_BOAT, EntityType.DARK_OAK_BOAT, EntityType.BIRCH_BOAT, EntityType.MANGROVE_BOAT, EntityType.SPRUCE_BOAT, EntityType.ACACIA_BOAT, EntityType.PALE_OAK_BOAT, EntityType.JUNGLE_BOAT);

	private static final class Racer {
		final Progress way;
		/** Their best run before this one. */
		final Time best;
		final int number;
		Vec3 spot = Vec3.ZERO, before = Vec3.ZERO;
		float yaw;
		AbstractBoat boat;
		/** Ticks they have been out of their boat, and how long after a way back a jump or a fall is still the one from before. */
		int ashore, calm;
		/** Their own pearls that were flying or floating somewhere a tick ago, and how far the swing of their hand was. */
		int pearls, swing = Integer.MAX_VALUE;
		/** {@code gone}: they have had enough of waiting for the others and do something else. */
		boolean back, record, gone;
		long won;
		Racer(Progress way, Time best, int number) { this.way = way; this.best = best; this.number = number; }
	}

	final UUID track;
	final String name;
	private final UUID id = UUID.randomUUID();
	private final MinecraftServer server;
	private final Route route;
	private final Course course;
	private final boolean alone;
	/** Others could race here when it began. Closing the track meanwhile takes nothing away from whoever is on the way. */
	private final boolean open;
	private final long fee;
	private final int depth;
	private Stage stage = Stage.GATHER;
	/** In this stage; in RUN this is the time of the race. */
	private int ticks;
	/** Who wants to be in while people can still join, and who has said no. */
	private final Set<UUID> joined = new LinkedHashSet<>(), refused = new HashSet<>();
	private final Map<UUID, Racer> racers = new LinkedHashMap<>();
	/** What the screens show now. */
	private final Map<UUID, Hud> shown = new HashMap<>();
	private boolean settled;
	private int deadline = LONGEST;
	private String note = "";
	private int noteAt;

	Heat(MinecraftServer server, Track t, boolean alone) {
		this.server = server;
		this.alone = alone;
		open = t.open();
		track = t.id();
		name = t.name();
		route = t.route();
		course = route.course();
		fee = Heats.fee(t);
		depth = t.depth();
	}

	boolean over() { return stage == Stage.OVER; }
	boolean gathers() { return stage == Stage.GATHER; }
	boolean has(UUID who) { return stage == Stage.GATHER ? joined.contains(who) : racers.containsKey(who) && !racers.get(who).gone; }
	/** At the finish or out, and only waiting for the others. */
	boolean waits(UUID who) { Racer r = racers.get(who); return r != null && !r.way.running(); }
	/** Whoever waits can go and race somewhere else. Their time and their place stay. */
	void release(UUID who) {
		if (!waits(who)) return;
		racers.get(who).gone = true;
		ServerPlayer p = Players.online(server, who);
		if (shown.remove(who) != null && p != null) Net.send(p, Hud.OFF);
	}
	/** On the way, or held for the countdown. */
	boolean runs(UUID who) { Racer r = racers.get(who); return r != null && r.way.running(); }
	int passed(UUID who) { Racer r = racers.get(who); return r == null ? 0 : r.way.passed(); }
	boolean lent(Entity e) { return racers.values().stream().anyMatch(r -> r.boat == e); }
	AbstractBoat boatOf(UUID who) { Racer r = racers.get(who); return r == null ? null : r.boat; }

	void tick() {
		ticks++;
		switch (stage) {
			case GATHER -> gather();
			case COUNT -> count();
			case RUN -> run();
			case OVER -> {}
		}
		if (stage != Stage.OVER) screens();
	}

	// ---- before the start ----

	private ServerLevel level() { return server.getLevel(route.dim()); }
	private double away(ServerPlayer p) { return p.level().dimension().equals(route.dim()) ? p.position().distanceTo(route.start().spot()) : Double.MAX_VALUE; }

	/** In or out, by a button. */
	void steps(ServerPlayer p, boolean in) {
		if (stage != Stage.GATHER) return;
		if (in) { refused.remove(p.getUUID()); joined.add(p.getUUID()); } else { joined.remove(p.getUUID()); refused.add(p.getUUID()); }
	}

	/** Everybody is there, no need to wait. */
	void now() { if (stage == Stage.GATHER && joined.size() > 1) ticks = Math.max(ticks, GATHER - 1); }

	private void gather() {
		joined.removeIf(who -> { ServerPlayer p = Players.online(server, who); return p == null || Away.is(p) || !p.isAlive() || away(p) > AROUND; });
		if (fee == 0) for (ServerPlayer p : server.getPlayerList().getPlayers())
			if (away(p) <= NEAR && !p.isSpectator() && p.isAlive() && !Away.is(p) && !refused.contains(p.getUUID()) && Heats.of(p.getUUID()) == null) joined.add(p.getUUID());
		if (joined.isEmpty()) { finish(); return; }
		if (ticks < GATHER) return;
		Track t = Tracks.get(server, track);
		List<ServerPlayer> ready = new ArrayList<>();
		for (UUID who : joined) {
			ServerPlayer p = Players.online(server, who);
			String why = t == null ? "This track is gone." : Heats.why(p, t);
			if (why.isEmpty()) ready.add(p); else Tracks.tell(p, why);
		}
		go(ready);
	}

	/** Fees, places, and three, two, one. */
	void go(List<ServerPlayer> all) {
		List<ServerPlayer> in = new ArrayList<>();
		for (ServerPlayer p : all) if (Purse.take(server, id, p.getUUID(), fee, "Race: " + name)) in.add(p); else Tracks.tell(p, "You need " + Money.text(fee) + " for this race.");
		if (in.size() < (alone ? 1 : 2)) {
			Purse.backAll(server, id);
			for (ServerPlayer p : in) Tracks.tell(p, "Nobody else came. You can run against the clock.");
			finish();
			return;
		}
		Track t = Tracks.get(server, track);
		List<Vec3> spots = spots(level(), route, in.size());
		for (ServerPlayer p : in) {
			Racer r = new Racer(new Progress(p.getUUID(), course), Time.of(t.best(), p.getUUID()), racers.size());
			r.spot = spots.get(racers.size());
			r.yaw = route.start().yaw();
			racers.put(p.getUUID(), r);
			p.closeContainer();
			put(r, p, r.spot, r.yaw);
		}
		Tracks.put(server, t.started());
		Tracks.number(server, t);
		stage = Stage.COUNT;
		ticks = 0;
	}

	private void count() {
		for (Racer r : racers.values()) {
			ServerPlayer p = Players.online(server, r.way.who);
			if (!r.way.running() || p == null) continue;
			String why = wrong(r, p);
			// The countdown holds them, so whoever is attacked must get free.
			if (why.isEmpty() && Fights.in(p)) why = "You are in a fight";
			if (!why.isEmpty()) { stop(r, p, why); continue; }
			r.back = false;
			// Their own game holds them, this is for those whose game does not.
			Entity e = r.boat != null ? r.boat : p;
			if (e.position().subtract(r.spot).horizontalDistanceSqr() > .3 || r.boat != null && p.getVehicle() != r.boat) put(r, p, r.spot, r.yaw);
		}
		if (racers.values().stream().noneMatch(r -> r.way.running())) { finish(); return; }
		int left = COUNT - ticks;
		if (left > 0) { if (left % 20 == 0) for (ServerPlayer p : online()) sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1); return; }
		stage = Stage.RUN;
		ticks = 0;
		for (Racer r : racers.values()) { ServerPlayer p = Players.online(server, r.way.who); if (p != null) { r.before = p.position(); r.calm = 0; r.pearls = p.getEnderPearls().size(); sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f); } }
	}

	// ---- places ----

	/** Where feet or a boat stand on a plate: on the ground, or on the water. */
	private static Vec3 on(ServerLevel level, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		return level.getFluidState(pos).is(FluidTags.WATER) ? new Vec3(at.x, pos.getY() + .9, at.z) : at;
	}

	/** Room for this many at the start: beside each other, then behind, and on the plate itself where there is nothing else to stand on. Nobody begins on the next plate. */
	private static List<Vec3> spots(ServerLevel level, Route route, int n) {
		Plate start = route.start();
		Vec3 mid = on(level, start.spot()), ahead = Vec3.atLowerCornerOf(start.facing().getUnitVec3i()), right = Vec3.atLowerCornerOf(start.facing().getClockWise().getUnitVec3i());
		List<Vec3> free = new ArrayList<>();
		if (n > 1) for (Grid.Slot s : Grid.slots(Math.max(route.boats() ? 4 : 2.6, start.reach()), route.boats() ? 2 : 1.3, 4)) {
			if (free.size() == n) break;
			Vec3 at = mid.add(right.scale(s.side())).add(ahead.scale(-s.back()));
			if (room(level, at, route.boats()) && !route.plate(0).crossed(at, at)) free.add(at);
		}
		if (free.size() == n) return free;
		List<Vec3> close = new ArrayList<>();
		for (int i = 0; i < n; i++) close.add(mid.add(right.scale(Grid.squeeze(i, n, .4))));
		return close;
	}

	private static boolean room(ServerLevel level, Vec3 at, boolean boat) {
		double half = boat ? .69 : .3;
		AABB box = new AABB(at.x - half, at.y + .01, at.z - half, at.x + half, at.y + 1.8, at.z + half);
		if (!level.noBlockCollision(null, box)) return false;
		BlockPos below = BlockPos.containing(at.x, at.y - .2, at.z);
		return !level.noBlockCollision(null, box.move(0, -.3, 0)) || boat && level.getFluidState(below).is(FluidTags.WATER);
	}

	private static void move(ServerPlayer p, Vec3 at, float yaw) {
		p.teleport(new TeleportTransition(p.level(), at, Vec3.ZERO, yaw, 0, TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
		p.clearFire();
		p.setTicksFrozen(0);
		p.setAirSupply(p.getMaxAirSupply());
	}

	/** Back to the start of the track, for another run. */
	static void carry(ServerPlayer p, Route r) { move(p, on(p.level(), r.start().spot()), r.start().yaw()); }

	/** Puts somebody on a place, in a boat of their own if this is a boat race. */
	private void put(Racer r, ServerPlayer p, Vec3 at, float yaw) {
		sink(r);
		move(p, at, yaw);
		if (route.boats()) {
			AbstractBoat boat = BOATS.get(r.number % BOATS.size()).create(level(), EntitySpawnReason.TRIGGERED);
			if (boat == null) return;
			boat.setInitialPos(at.x, at.y, at.z);
			boat.setYRot(yaw);
			// Nobody can break it, so it never drops anything.
			boat.setInvulnerable(true);
			boat.addTag(Heats.LENT);
			r.boat = boat;
			level().addFreshEntity(boat);
			p.startRiding(boat, true, false);
			p.setYRot(yaw);
		}
		r.before = p.position();
		r.ashore = 0;
		r.calm = CALM;
		r.back = false;
	}

	private static void sink(Racer r) {
		if (r.boat == null) return;
		r.boat.ejectPassengers();
		r.boat.discard();
		r.boat = null;
	}

	// ---- on the way ----

	private List<ServerPlayer> online() { return racers.keySet().stream().map(who -> Players.online(server, who)).filter(java.util.Objects::nonNull).toList(); }

	/** Why this run does not count any more, or nothing. */
	private String wrong(Racer r, ServerPlayer p) {
		if (!p.isAlive()) return "You died";
		if (Away.is(p) || p.isSpectator()) return "You are somewhere else";
		if (!p.level().dimension().equals(route.dim()) || !route.area().contains(p.position())) return "You left the track";
		if (p.isFallFlying()) return "Elytra do not count";
		if (p.isAutoSpinAttack()) return "A flying trident does not count";
		if (p.getAbilities().flying) return "Flying does not count";
		if (!Heats.helped(p).isEmpty()) return "Potions do not count";
		// Minecarts can be a part of the way, a horse is not.
		if (!route.boats() && p.getVehicle() != null && !(p.getVehicle() instanceof AbstractMinecart)) return "Riding does not count";
		return "";
	}

	private void run() {
		for (Racer r : racers.values()) {
			if (!r.way.running()) continue;
			ServerPlayer p = Players.online(server, r.way.who);
			if (p == null) { out(r, "Gone"); continue; }
			String why = wrong(r, p);
			if (why.isEmpty() && ticks >= deadline) why = "Too late";
			if (!why.isEmpty()) { stop(r, p, why); continue; }
			step(r, p);
		}
		List<Racer> there = racers.values().stream().filter(r -> r.way.finish() == ticks).toList();
		if (!settled && !there.isEmpty()) {
			settle(there);
			if (racers.size() > 1) deadline = Math.min(deadline, ticks + Math.max(AFTER, ticks));
		}
		if (racers.values().stream().noneMatch(r -> r.way.running())) finish();
	}

	private void step(Racer r, ServerPlayer p) {
		Vec3 now = p.position();
		boolean seated = r.boat == null || p.getVehicle() == r.boat && !r.boat.isRemoved();
		if (route.boats() && r.boat != null) for (Entity e : List.copyOf(r.boat.getPassengers())) if (e != p) e.stopRiding();
		if (!seated) r.ashore++; else r.ashore = 0;
		// A pearl that was thrown long ago and floats in bubbles somewhere can still carry them away.
		int pearls = p.getEnderPearls().size();
		boolean landed = pearls < r.pearls;
		r.pearls = pearls;
		if (landed && now.distanceToSqr(r.before) > 9) { stop(r, p, "Ender pearls do not count"); return; }
		if (lunges(r, p)) { Tracks.tell(p, "Lunging does not count."); back(r, p); return; }
		// The way to a concert or home again. Boats are left behind by it, so whoever sits in theirs came by themselves.
		if (r.boat == null && Route.carried(r.before, now)) { Tracks.tell(p, "Only your own steps count."); back(r, p); return; }
		// A wind charge would throw them far, whoever has fired it.
		if (r.back || r.ashore > 15 || !p.level().getEntitiesOfClass(AbstractWindCharge.class, p.getBoundingBox().inflate(3)).isEmpty()) { back(r, p); return; }
		if (r.calm > 0) { r.calm--; if (now.distanceToSqr(r.before) > 9) { r.before = now; return; } }
		if (seated) for (int i = 0; i < 4 && r.way.running() && route.plate(r.way.next()).crossed(r.before, now); i++) pass(r, p);
		r.before = now;
		if (r.calm == 0 && r.way.running() && now.y < Math.min(route.plate(r.way.last()).pos().getY(), route.plate(r.way.next()).pos().getY()) - depth) back(r, p);
	}

	/** A spear with this enchantment throws whoever stabs with it forward, and nothing tells beforehand. So it is seen by the swing that has just begun. */
	private static boolean lunges(Racer r, ServerPlayer p) {
		int before = r.swing;
		r.swing = p.swinging ? p.swingTime : Integer.MAX_VALUE;
		return r.swing < before && p.getMainHandItem().getEnchantments().keySet().stream().anyMatch(e -> e.is(Enchantments.LUNGE));
	}

	/** To the last plate. Whoever must not be carried now stays and has to wait for it: until then no plate counts, and the way hurts them like everybody else. */
	private void back(Racer r, ServerPlayer p) {
		Plate last = route.plate(r.way.last());
		if (p.position().distanceTo(last.spot()) > Heats.CARRIED) { stop(r, p, "Too far from the last checkpoint"); return; }
		String held = Heats.held(p);
		if (!held.isEmpty()) {
			r.back = true;
			r.before = p.position();
			if (ticks % 20 == 0) Tracks.tell(p, held);
			return;
		}
		// Without a plate behind them they stand where they have started, not all on the same place.
		put(r, p, r.way.passed() == 0 ? r.spot : on(level(), last.spot()), last.yaw());
		sound(p, SoundEvents.ENDERMAN_TELEPORT, 1.5f);
	}

	private void pass(Racer r, ServerPlayer p) {
		Plate plate = route.plate(r.way.next());
		boolean done = r.way.pass(ticks);
		Tracks.sparks(level(), plate, done);
		if (done) arrive(r, p); else sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), Math.min(1.9f, .9f + r.way.passed() * .06f));
	}

	/** Over the last plate: the time counts from this moment, whatever happens to the others. */
	private void arrive(Racer r, ServerPlayer p) {
		sink(r);
		Track t = Tracks.get(server, track);
		if (t == null) return;
		if (alone) t = intoJackpot(t);
		Time run = new Time(r.way.who, ticks, r.way.splits(), Clock.now(server)), first = t.best().isEmpty() ? null : t.best().getFirst();
		r.record = Time.record(t.best(), ticks);
		t = t.ran(run);
		long pot = t.pot();
		// Only a run that others could make too may take their money.
		if (r.record && pot > 0 && open) t = t.jackpot(Map.of()); else pot = 0;
		Tracks.put(server, t);
		if (pot > 0) { Money.earn(server, r.way.who, pot, Money.Source.PRIZE, "Jackpot of " + name); r.won += pot; }
		sound(p, r.record ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1);
		String who = Players.name(server, r.way.who);
		if (!alone) say(who + " is at the finish: " + Time.text(ticks));
		if (!r.record || first == null || first.who().equals(r.way.who)) return;
		Notify.send(server, first.who(), Races.APP, name, who + " was " + Time.apart(first.ticks() - ticks).substring(1) + " s faster than you: " + Time.text(ticks) + ".");
		if (open && t.best().size() >= 3) News.publish(server, who + " is the fastest on " + name, "After " + Time.text(ticks) + " it was over, " + Time.apart(first.ticks() - ticks).substring(1) + " s before " + Players.name(server, first.who()) + (pot > 0 ? ". The jackpot of " + Money.text(pot) + " goes along with it." : "."),
			new ItemStack(route.boats() ? net.minecraft.world.item.Items.OAK_BOAT : Races.FINISH));
	}

	private void stop(Racer r, ServerPlayer p, String why) {
		out(r, why);
		sound(p, SoundEvents.NOTE_BLOCK_BASS.value(), .7f);
		if (!alone) say(Players.name(server, r.way.who) + " is out");
	}

	/** Whoever is out during the countdown has not raced and gets the fee back. Later it stays in the race, also when the connection is gone, or everybody would close the game when a run goes badly. */
	private void out(Racer r, String why) {
		if (stage == Stage.COUNT) Purse.back(server, id, r.way.who);
		r.way.stop(why);
		sink(r);
	}

	// ---- money ----

	/** The builder's part of the fees, paid at once. */
	private Track payBuilder(Track t, long part) {
		if (part <= 0) return t;
		long got = Money.earn(server, t.owner(), part, Money.Source.SHOP, "Entries: " + name);
		if (!racers.containsKey(t.owner())) Notify.send(server, t.owner(), Races.APP, name, (alone ? Players.name(server, racers.keySet().iterator().next()) + " has raced on your track." : racers.size() + " players have raced on your track.") + " You get " + Money.text(got) + (got < part ? ", the rest went to your loan." : "."));
		return t.earned(part);
	}

	/** A run against the clock, or a race nobody has finished: what is left of the fees waits for whoever beats the best time. */
	private Track intoJackpot(Track t) {
		settled = true;
		Map<UUID, Long> paid = Purse.empty(server, id);
		for (Map.Entry<UUID, Long> e : Fees.rest(paid, t.owner()).entrySet()) t = t.paidIn(e.getKey(), e.getValue());
		return payBuilder(t, Fees.of(paid, t.owner()).builder());
	}

	/** The first ones are there. Usually that is one; in the same twentieth of a second they share. */
	private void settle(List<Racer> first) {
		settled = true;
		Track t = Tracks.get(server, track);
		if (t == null) { Purse.backAll(server, id); return; }
		Map<UUID, Long> paid = Purse.empty(server, id);
		if (paid.isEmpty()) return;
		Fees.Shares s = Fees.of(paid, t.owner());
		Tracks.put(server, payBuilder(t, s.builder()));
		for (int i = 0; i < first.size(); i++) {
			long much = s.pot() / first.size() + (i < s.pot() % first.size() ? 1 : 0);
			Money.earn(server, first.get(i).way.who, much, Money.Source.PRIZE, "Won: " + name);
			first.get(i).won += much;
		}
	}

	// ---- leaving ----

	void wantsBack(UUID who) { Racer r = racers.get(who); if (r != null && stage == Stage.RUN && r.way.running()) r.back = true; }

	/** By the button. Whoever is not too far away stands at the start again. */
	void givesUp(ServerPlayer p) {
		Racer r = racers.get(p.getUUID());
		if (r == null || !r.way.running() || stage != Stage.RUN && stage != Stage.COUNT) return;
		boolean near = wrong(r, p).isEmpty() && away(p) <= Heats.CARRIED && Heats.held(p).isEmpty();
		stop(r, p, "You gave up");
		if (near) carry(p, route);
	}

	/** The connection is gone. */
	void left(ServerPlayer p) {
		joined.remove(p.getUUID());
		shown.remove(p.getUUID());
		Racer r = racers.get(p.getUUID());
		if (r == null) return;
		if (r.way.running()) { out(r, "Gone"); if (!alone) say(Players.name(server, p.getUUID()) + " is gone"); }
		sink(r);
	}

	/** Stops everything; nobody has paid anything. */
	void cancel(String why) {
		Purse.backAll(server, id);
		settled = true;
		for (Racer r : racers.values()) { r.way.stop(why); sink(r); }
		for (ServerPlayer p : online()) Tracks.tell(p, why);
		racers.values().removeIf(r -> r.way.finish() < 0);
		finish();
	}

	/** Whether this damage goes through. A race only protects from the way itself and from the other racers, never from anybody else, also not during the countdown. */
	boolean mayHurt(ServerPlayer p, DamageSource by, boolean theWay) {
		Racer r = racers.get(p.getUUID());
		if (r == null || !r.way.running()) return true;
		if (by.getEntity() instanceof ServerPlayer o && o != p && runs(o.getUUID())) return false;
		if (!theWay || Fights.in(p)) return true;
		// A jump down as deep as the builder allows is a part of the way and only does not hurt.
		if (!by.is(DamageTypeTags.IS_FALL) || p.fallDistance > depth + 1) r.back = true;
		return false;
	}

	private void finish() {
		if (stage == Stage.OVER) return;
		if (stage == Stage.COUNT && !settled) { Purse.backAll(server, id); settled = true; }
		stage = Stage.OVER;
		if (!settled && !racers.isEmpty()) { Track t = Tracks.get(server, track); if (t == null) Purse.backAll(server, id); else Tracks.put(server, intoJackpot(t)); }
		for (UUID who : shown.keySet()) { ServerPlayer p = Players.online(server, who); if (p != null) Net.send(p, Hud.OFF); }
		List<Standing> order = Standing.order(racers.values().stream().map(r -> r.way.standing()).toList());
		Track t = Tracks.get(server, track);
		for (Racer r : racers.values()) {
			sink(r);
			ServerPlayer p = Players.online(server, r.way.who);
			// Who is in a tournament by now has other things to look at.
			if (p == null || t == null || r.gone || Away.is(p)) continue;
			if (alone && r.way.finish() < 0) { Tracks.tell(p, r.way.out() + ". This run does not count."); continue; }
			List<RacesNet.Line> lines = order.stream().map(s -> Heats.line(server, s.who(), Math.max(0, s.finish()), racers.get(s.who()).way.out(), p)).toList();
			boolean compare = r.best != null && r.best.splits().size() == course.steps();
			long again = alone && (t.open() || t.owner().equals(p.getUUID())) && away(p) <= Heats.CARRIED ? Heats.fee(t) : -1;
			if (again >= 0) Heats.mayGoAgain(p, track);
			Net.send(p, new RacesNet.Result(track, name, alone, Math.max(0, r.way.finish()), r.best == null ? 0 : r.best.ticks(), r.record, r.won, lines, r.way.splits(), compare ? r.best.splits() : List.of(), course.checkpoints(), again));
		}
	}

	// ---- what they see and hear ----

	private void say(String line) { note = line; noteAt = server.getTickCount(); }

	private void screens() {
		Set<UUID> now = new HashSet<>();
		if (stage == Stage.GATHER) {
			List<String> names = joined.stream().map(who -> Players.name(server, who)).toList();
			for (ServerPlayer p : server.getPlayerList().getPlayers()) if (joined.contains(p.getUUID()) || away(p) <= AROUND && !Away.is(p) && Heats.of(p.getUUID()) == null) {
				now.add(p.getUUID());
				show(p, new Hud(Phase.GATHER, name, Math.max(0, GATHER - ticks), joined.contains(p.getUUID()), fee, names, 0, course.checkpoints(), course.laps(), 0, route.start().pos(), Hud.NO_TIME, route.boats(), false, ""));
			}
		} else {
			List<Standing> all = racers.values().stream().map(r -> r.way.standing()).toList();
			List<String> names = Standing.order(all).stream().map(s -> Players.name(server, s.who())).toList();
			String line = server.getTickCount() - noteAt < 80 ? note : "";
			for (Racer r : racers.values()) {
				ServerPlayer p = Players.online(server, r.way.who);
				if (p == null || r.gone || Away.is(p)) continue;
				now.add(p.getUUID());
				boolean going = r.way.running();
				Integer apart = r.way.apart(r.best);
				Phase phase = stage == Stage.COUNT ? Phase.COUNT : going ? Phase.RUN : Phase.WAIT;
				// Who is done sees how long the others still have.
				int time = phase == Phase.COUNT ? Math.max(0, COUNT - ticks) : phase == Phase.RUN ? ticks : Math.max(0, deadline - ticks);
				show(p, new Hud(phase, name, time, true, r.way.finish() >= 0 ? r.way.finish() : 0, names, r.way.passed(), course.checkpoints(), course.laps(), Standing.place(all, r.way.who), going ? route.plate(r.way.next()).pos() : BlockPos.ZERO, apart == null ? Hud.NO_TIME : apart,
					route.boats(), alone, going || r.way.finish() >= 0 || !line.isEmpty() ? line : r.way.out()));
			}
			// The next plate glitters a little, only for whoever has to go there.
			if (stage == Stage.RUN && ticks % 6 == 0) for (Racer r : racers.values()) {
				ServerPlayer p = r.way.running() ? Players.online(server, r.way.who) : null;
				if (p == null) continue;
				Plate next = route.plate(r.way.next());
				double wide = .35 + next.reach();
				level().sendParticles(p, net.minecraft.core.particles.ParticleTypes.END_ROD, true, false, next.spot().x, next.spot().y + 1.2, next.spot().z, 2, wide * .5, .7, wide * .5, .005);
			}
		}
		for (UUID who : List.copyOf(shown.keySet())) if (!now.contains(who)) { shown.remove(who); ServerPlayer p = Players.online(server, who); if (p != null) Net.send(p, Hud.OFF); }
	}

	/** Only when something has changed, and once a second so that the clocks stay together. */
	private void show(ServerPlayer p, Hud h) {
		Hud old = shown.get(p.getUUID());
		boolean same = old != null && still(old).equals(still(h));
		if (same && server.getTickCount() % 20 != 0) return;
		shown.put(p.getUUID(), h);
		Net.send(p, h);
	}
	private static Hud still(Hud h) { return new Hud(h.phase(), h.name(), 0, h.in(), h.fee(), h.names(), h.passed(), h.checkpoints(), h.laps(), h.place(), h.next(), h.apart(), h.boats(), h.alone(), h.note()); }

	private void sound(ServerPlayer p, SoundEvent s, float pitch) { p.connection.send(new ClientboundSoundEntityPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(s), SoundSource.PLAYERS, p, .8f, Mth.clamp(pitch, .5f, 2), p.getRandom().nextLong())); }
}
