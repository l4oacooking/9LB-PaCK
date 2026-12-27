package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * Everybody who works in this world, and who gives them a body. They live at their place, in a village or where a player has taken them ({@link Guest}), and are simply there, whatever was talked about and also while they get goods for somebody.
 * Only for a hole they go away: they walk to it, or if it is too far for that, out of sight here and into sight there.
 */
public final class Crew {
	private static final Store<Map<UUID, Person>> PEOPLE = new Store<>("workers_people", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Person.CODEC), Map::of);
	/** Villages that have people already, by the chunk they begin in. In worlds from before 2026-12-27 that was one to three; those that are not in {@link #TOWNS} yet are filled up once. */
	private static final Store<List<String>> VILLAGES = new Store<>("workers_villages", Codec.STRING.listOf(), List::of);
	/** @param people how many belong there @param wide how far from the middle the houses stand */
	private record Town(BlockPos middle, int people, int wide) {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("middle").forGetter(Town::middle), Codec.INT.optionalFieldOf("people", Village.LEAST).forGetter(Town::people), Codec.INT.optionalFieldOf("wide", 28).forGetter(Town::wide)).apply(i, Town::new));
	}
	private static final Store<Map<String, Town>> TOWNS = new Store<>("workers_towns", Codec.unboundedMap(Codec.STRING, Town.CODEC), Map::of);
	/** Somebody who was lost is back after this. */
	private static final long LOST_FOR = 3 * Clock.DAY;
	/** How near a player must be for them to be there, and how far away before they are not. No game shows a person from farther away than 160 blocks, so nobody sees them come or go. */
	private static final int NEAR = 176, FAR = 208;
	/** Somebody who has to go to a hole far away waits so long, in ticks, for a moment in which nobody looks. */
	private static final int SHY = 60 * 20;

	private record Leaving(Vec3 to, int from) {}
	private record Task(int at, Runnable what) {}

	private static final Map<UUID, Worker> BODIES = new HashMap<>();
	private static final Map<UUID, Leaving> LEAVING = new HashMap<>();
	/** Who should be at home, but a player is looking at every place where they could come from; and for how many seconds. */
	private static final Map<UUID, Integer> SEEN = new HashMap<>();
	private static final Map<UUID, Digging> DIGS = new HashMap<>();
	private static final Map<UUID, Follow> FOLLOWS = new HashMap<>();
	private static final Map<String, Town> FOUND = new HashMap<>();
	private static final List<Task> TASKS = new ArrayList<>();
	private static final Map<Long, Integer> KEPT = new HashMap<>();
	/** The tick at which to write what has changed, and whether to write the whole world. */
	private static int writeAt = Integer.MAX_VALUE;
	private static boolean writeAll;

	private Crew() {}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> { if (!server.getPlayerList().getPlayers().isEmpty()) tick(server); });
		ServerChunkEvents.CHUNK_LOAD.register(Crew::look);
		ServerLifecycleEvents.SERVER_STARTING.register(server -> forget());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
	}

	private static void forget() { BODIES.clear(); LEAVING.clear(); SEEN.clear(); DIGS.clear(); FOLLOWS.clear(); FOUND.clear(); TASKS.clear(); KEPT.clear(); writeAt = Integer.MAX_VALUE; writeAll = false; Talk.forget(); Glows.forget(); Survey.forget(); }

	// ---- who ----

	public static Map<UUID, Person> all(MinecraftServer server) { return PEOPLE.get(server); }
	public static Person person(MinecraftServer server, UUID id) { return id == null ? null : PEOPLE.get(server).get(id); }

	public static void save(MinecraftServer server, Person p) {
		Map<UUID, Person> all = new HashMap<>(PEOPLE.get(server));
		all.put(p.id(), p);
		PEOPLE.set(server, Map.copyOf(all));
	}

	/**
	 * Something was dug. The game writes a changed chunk within seconds, but what is kept here only every few minutes, and after a crash everything dug since then would be gone.
	 * So it is written soon, too, and everybody's pockets with it, which have to be as new as the money. The same when somebody moves.
	 */
	static void dug(MinecraftServer server) { writeAt = Math.min(writeAt, server.getTickCount() + 30 * 20); }

	/** Goods have left their hands for a chest or the ground. Everything is written in this tick, like every few minutes anyway, so that after a crash the goods are in exactly one place. */
	static void delivered() { writeAll = true; }

	private static void write(MinecraftServer server) {
		if (writeAll) server.saveEverything(true, false, false);
		else if (server.getTickCount() >= writeAt) { server.getPlayerList().saveAll(); server.overworld().getDataStorage().scheduleSave(); }
		else return;
		writeAll = false;
		writeAt = Integer.MAX_VALUE;
	}

	/** Somebody new who lives here from now on. */
	public static Person join(MinecraftServer server, GlobalPos home, Trade trade, RandomSource r) {
		RandomGenerator random = new java.util.Random(r.nextLong());
		Set<String> taken = new HashSet<>();
		PEOPLE.get(server).values().forEach(p -> taken.add(p.name()));
		Person p = new Person(UUID.randomUUID(), Lines.name(random, taken), trade, 3 + r.nextInt(4), 700 + r.nextInt(180), home, Map.of(), Optional.empty(), 0);
		save(server, p);
		return p;
	}

	/** Takes somebody out of the world for good. Nothing in the game does that; tests clean up with it. */
	public static void remove(MinecraftServer server, UUID id) {
		Worker b = body(id);
		if (b != null) b.discard();
		BODIES.remove(id);
		lay(id, b);
		LEAVING.remove(id);
		SEEN.remove(id);
		FOLLOWS.remove(id);
		Map<UUID, Person> all = new HashMap<>(PEOPLE.get(server));
		all.remove(id);
		PEOPLE.set(server, Map.copyOf(all));
	}

	static ItemStack tool(Trade t) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(t.tool))); }
	static void tell(MinecraftServer server, UUID player, String title, String text) { Notify.send(server, player, "workers", title, text); }

	// ---- bodies ----

	/** The body of somebody, or null while nobody could see them. */
	public static Worker body(UUID person) {
		Worker b = BODIES.get(person);
		if (b != null && b.isRemoved()) { BODIES.remove(person); return null; }
		return b;
	}

	static Worker appear(ServerLevel level, Person p, Vec3 at) { return enter(level, p, make(level, p, at)); }

	/** A body that is not in the world yet. */
	static Worker make(ServerLevel level, Person p, Vec3 at) {
		Worker b = Workers.WORKER.create(level, EntitySpawnReason.EVENT);
		b.snapTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
		b.become(p);
		return b;
	}

	/** Now it is, and it is the only one of this person. */
	static Worker enter(ServerLevel level, Person p, Worker b) {
		Worker old = body(p.id());
		if (old != null) old.discard();
		BODIES.put(p.id(), b);
		level.addFreshEntity(b);
		return b;
	}

	/** Keeps the world around a place awake for the next seconds. Call it again and again while it is needed. */
	static void keep(ServerLevel level, BlockPos pos) {
		long key = ChunkPos.asLong(pos) * 31 + level.dimension().identifier().hashCode();
		int now = level.getServer().getTickCount();
		Integer last = KEPT.get(key);
		if (last != null && now - last < 20) return;
		if (KEPT.size() > 200) KEPT.clear();
		KEPT.put(key, now);
		level.getChunkSource().addTicketWithRadius(Workers.WORKING, new ChunkPos(pos), 3);
	}

	static void later(MinecraftServer server, int ticks, Runnable what) { TASKS.add(new Task(server.getTickCount() + ticks, what)); }

	/** To or from a hole that is too far to walk: they walk off and are gone once nobody can see it. */
	static void leave(MinecraftServer server, UUID id) {
		Worker b = body(id);
		if (b == null) return;
		b.idle = false;
		LEAVING.put(id, new Leaving(wayOut(b), server.getTickCount()));
	}

	private static Vec3 wayOut(Worker b) {
		ServerLevel level = (ServerLevel) b.level();
		Vec3 hidden = Spots.unseen(level, b.position(), 8, 28, level.random);
		if (hidden != null) return hidden;
		ServerPlayer near = (ServerPlayer) level.getNearestPlayer(b, 64);
		Vec3 way = near == null ? new Vec3(1, 0, 0) : b.position().subtract(near.position()).multiply(1, 0, 1);
		Vec3 to = b.position().add((way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize()).yRot(level.random.nextFloat() - 0.5f).scale(24)), ground = Spots.stand(level, BlockPos.containing(to), 3, 6);
		return ground == null ? to : ground;
	}

	/** Somebody was hit. They do not hit back, they take some steps away and do not talk to this player for a while. */
	static void hit(Worker body, ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		Person p = person(server, body.person);
		if (p == null || server.getTickCount() - body.lastHit < 20) return;
		body.lastHit = server.getTickCount();
		body.face(Mood.ANGRY, 200);
		body.sigh(0.8f);
		boolean works = p.job().isPresent();
		Person.Customer c = p.customer(player.getUUID());
		// Whoever has paid them is still served, everybody else is ignored for a while.
		if (!works) save(server, p.with(player.getUUID(), new Person.Customer(c.deals(), c.haggle(), Math.max(c.doneUntil(), Clock.now(server) + 5 * Clock.MINUTE))));
		Talk.close(player, p.id());
		Talk.hint(player, p.name() + ": \"" + Lines.say(Lines.When.HIT, new java.util.Random(), "") + "\"");
		if (!body.idle) return;
		Vec3 way = body.position().subtract(player.position()).multiply(1, 0, 1);
		Vec3 to = Spots.stand((ServerLevel) body.level(), BlockPos.containing(body.position().add((way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize()).scale(4))), 1, 2);
		body.act(Worker.Act.STAND);
		if (to != null) body.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
	}

	/** Something beyond this world took them. They are back after some days, and whoever has paid gets their money. Who is with a player gets away with a fright. */
	static void lost(MinecraftServer server, Worker body) {
		Person p = person(server, body.person);
		body.discard();
		if (p == null || p.guest().isPresent() && p.job().filter(j -> j.dig().isPresent()).isEmpty()) return;
		stop(server, p, p.name() + " had an accident.");
		save(server, person(server, p.id()).lost(Clock.now(server) + LOST_FOR));
	}

	// ---- the end of a job ----

	/** A hole is finished, or as far as it goes. What was not done is paid back. */
	static void done(MinecraftServer server, Person p, Job job) {
		long back = end(server, p, job);
		tell(server, job.customer(), p.name() + " is done", Digging.result(job, back));
		job.dig().filter(d -> d.dug() >= 2000).ifPresent(d -> News.publish(server, String.format(java.util.Locale.ROOT, "%s digs %,d blocks", p.name(), d.dug()),
			"The hole belongs to " + Players.name(server, job.customer()) + ". Nobody knows what it is for. " + p.name() + " says: \"Nor do I.\"", tool(p.trade())));
	}

	/** Goods are ready. The customer finds them in their pockets, wherever they are; what does not fit, or cannot come right now, waits for them ({@link Give}). */
	static void deliver(MinecraftServer server, Person p, Job job, List<ItemStack> goods) {
		// First they are no longer theirs, then the player has them.
		end(server, p, job);
		goods.forEach(x -> Give.to(server, job.customer(), x));
		// Written in this tick, people and pockets together, or after a crash the goods would come a second time.
		writeAt = server.getTickCount();
		if (goods.isEmpty()) return;
		ServerPlayer customer = Players.online(server, job.customer());
		tell(server, job.customer(), "Your order is here", "Your " + Errands.count(goods) + " " + Errands.title(job.errand().orElseThrow()) + " are here, from " + p.name() + "." + (customer != null && Away.is(customer) ? " You get them when you are back." : ""));
	}

	/** They are free again and the job is no more. Returns what was paid back. */
	private static long end(MinecraftServer server, Person p, Job job) {
		long back = job.dig().map(d -> Wages.refund(job.paid(), d.done(), d.total())).orElse(0L);
		Person.Customer c = p.customer(job.customer());
		// Only real work makes a good customer.
		boolean counts = job.dig().map(d -> d.share() >= 0.5).orElse(true);
		save(server, p.with(job.customer(), new Person.Customer(c.deals() + (counts ? 1 : 0), Optional.empty(), c.doneUntil())).with((Job) null));
		if (back > 0) Money.earn(server, job.customer(), back, Money.Source.REFUND, p.name() + ": work not done");
		Worker b = body(p.id());
		lay(p.id(), b);
		if (b != null) { b.busy(null); b.face(Mood.HAPPY, 200); }
		if (job.dig().isPresent()) goHome(server, p);
		return back;
	}

	/** After a hole, or when their place is another one now. If it is near they walk there, and {@link #presence} shows them the way. */
	private static void goHome(MinecraftServer server, Person p) {
		Worker b = body(p.id());
		if (b == null) return;
		b.loaded(false);
		b.hold(tool(p.trade()));
		// Presence looks for the right place again.
		b.home = null;
		// On the way with somebody: they go after them again.
		if (p.guest().filter(g -> !g.lives() && Follow.host(server, g) != null).isPresent()) return;
		if (far(b, p.place(), Digging.CHEST_FAR)) leave(server, p.id()); else b.comesHome();
	}

	private static boolean far(Worker b, GlobalPos from, int blocks) { return b.level().dimension() != from.dimension() || !from.pos().closerToCenterThan(b.position(), blocks); }

	// ---- with a player ----

	/** How many are with a player, on the way or at home; one of them not counted. */
	public static int guests(MinecraftServer server, UUID host, UUID but) { return (int) PEOPLE.get(server).values().stream().filter(p -> !p.id().equals(but) && p.guest().filter(g -> g.host().equals(host)).isPresent()).count(); }

	/** They set off with a player. */
	static void come(ServerPlayer host, Person p, Worker body) {
		MinecraftServer server = host.level().getServer();
		LEAVING.remove(p.id());
		save(server, p.comes(host.getUUID(), GlobalPos.of(body.level().dimension(), body.blockPosition()), Clock.now(server)));
		dug(server);
		body.idle = false;
		body.busy(null);
		body.halt();
		body.act(Worker.Act.STAND);
	}

	/** From now on they live where they stand. False if they cannot: no ground to stand on, or the home of somebody else. */
	static boolean stay(ServerPlayer host, Person p, Worker body) {
		ServerLevel level = (ServerLevel) body.level();
		Vec3 spot = Spots.stand(level, body.blockPosition(), 2, 2);
		if (spot == null || Homes.ownerAt(level, BlockPos.containing(spot)).filter(o -> !o.equals(host.getUUID())).isPresent()) return false;
		FOLLOWS.remove(p.id());
		save(level.getServer(), p.stays(GlobalPos.of(level.dimension(), BlockPos.containing(spot))));
		dug(level.getServer());
		body.halt();
		body.home = null;
		presence(level.getServer(), person(level.getServer(), p.id()));
		return true;
	}

	/** Back to their old place in the village. */
	static void back(MinecraftServer server, Person p) {
		FOLLOWS.remove(p.id());
		Person q = p.goesBack();
		save(server, q);
		dug(server);
		goHome(server, q);
	}

	/** The player they went with did not come back for days. */
	static void giveUp(MinecraftServer server, Person p) {
		FOLLOWS.remove(p.id());
		Person q = p.givesUp();
		save(server, q);
		goHome(server, q);
		tell(server, p.guest().orElseThrow().host(), p.name() + " went home", "You were away for days, so " + p.name() + " is back " + (q.guest().isPresent() ? "at your place." : "in the village."));
	}

	/** The pickaxe is put down, and a half broken block is whole again. */
	private static void lay(UUID id, Worker body) {
		Digging d = DIGS.remove(id);
		if (d != null && body != null) d.stop((ServerLevel) body.level(), body);
	}

	/** Ends a job early: what they carry goes to the customer, and the money for the rest too. */
	static void stop(MinecraftServer server, Person p, String why) {
		Job job = p.job().orElse(null);
		if (job == null) return;
		// Goods that are not there yet were not delivered at all.
		long back = job.dig().map(d -> Wages.refund(job.paid(), d.done(), d.total())).orElse(job.errand().filter(Job.Errand::back).isPresent() ? 0 : job.paid());
		save(server, p.with((Job) null));
		job.pack().forEach(s -> Give.to(server, job.customer(), s));
		if (back > 0) Money.earn(server, job.customer(), back, Money.Source.REFUND, p.name() + ": work not done");
		Worker b = body(p.id());
		lay(p.id(), b);
		tell(server, job.customer(), why, back > 0 ? Money.text(back) + " back for what was not done." : "Everything was paid and delivered.");
		if (b != null) b.busy(null);
		if (job.dig().isPresent()) goHome(server, p);
	}

	// ---- time ----

	private static void tick(MinecraftServer server) {
		int t = server.getTickCount();
		if (!TASKS.isEmpty()) { List<Task> due = TASKS.stream().filter(x -> x.at <= t).toList(); TASKS.removeAll(due); due.forEach(x -> x.what.run()); }
		for (UUID id : List.copyOf(LEAVING.keySet())) walkOff(server, id, t);
		for (Person p : PEOPLE.get(server).values()) p.job().ifPresent(job -> { if (job.dig().isEmpty()) Errands.tick(server, p, job); else if (!LEAVING.containsKey(p.id())) DIGS.computeIfAbsent(p.id(), k -> new Digging()).tick(server, p, job); });
		for (Person p : PEOPLE.get(server).values()) if (p.onTheWay() && p.job().filter(j -> j.dig().isPresent()).isEmpty() && !LEAVING.containsKey(p.id()) && p.lostUntil() <= Clock.now(server)) FOLLOWS.computeIfAbsent(p.id(), k -> new Follow()).tick(server, p, p.guest().orElseThrow());
		write(server);
		Talk.tick(server);
		if (t % 10 == 0) Glows.tell(server);
		if (t % 20 != 0) return;
		for (Person p : PEOPLE.get(server).values()) presence(server, p);
		if (!FOUND.isEmpty()) settle(server);
		if (t % 200 == 0) refill(server);
		if (t % 100 == 0) Glows.check(server);
	}

	private static void walkOff(MinecraftServer server, UUID id, int t) {
		Leaving l = LEAVING.get(id);
		Worker b = body(id);
		Person p = person(server, id);
		// A new hole that is near: they turn round.
		if (b == null || p == null || p.job().filter(j -> j.dig().isPresent() && Digging.near(j, b)).isPresent()) { LEAVING.remove(id); return; }
		if (t - l.from > SHY || t % 5 == 0 && t - l.from > 40 && !Spots.seen((ServerLevel) b.level(), b.position())) { LEAVING.remove(id); b.discard(); return; }
		if (b.step(l.to, 2, 1.1) || b.stuck()) LEAVING.put(id, new Leaving(wayOut(b), l.from));
	}

	/** Everybody who does not dig and is not on the way with somebody is at home: gives them a body while a player is around, and takes it away when all are far off. */
	private static void presence(MinecraftServer server, Person p) {
		if (LEAVING.containsKey(p.id()) || p.job().filter(j -> j.dig().isPresent()).isPresent() || p.lostUntil() > Clock.now(server)) return;
		if (p.guest().filter(g -> !g.lives() && Follow.host(server, g) != null).isPresent()) return;
		BlockPos at = p.place().pos();
		ServerLevel level = server.getLevel(p.place().dimension());
		if (level == null) return;
		Worker b = body(p.id());
		// Whoever got so far away does not walk back but leaves quietly.
		if (b != null && far(b, p.place(), 64)) { leave(server, p.id()); return; }
		double least = level.players().stream().filter(x -> !x.isSpectator()).mapToDouble(x -> x.distanceToSqr(Vec3.atCenterOf(at))).min().orElse(Double.MAX_VALUE);
		if (b != null && least > FAR * FAR) { b.discard(); return; }
		if (b == null) {
			if (least > NEAR * NEAR || !level.isLoaded(at)) return;
			Vec3 home = place(level, at), from = home;
			// Somebody who is looking there sees them come walking, not appear out of nothing. For a player who has only just joined everything appears, and a helper who lives in a closed room is simply in it.
			if (Spots.seen(level, home, 100)) {
				from = Spots.unseen(level, home, 8, 24, level.random);
				if (from == null && SEEN.merge(p.id(), 1, Integer::sum) < 10) return;
				if (from == null) from = home;
			}
			SEEN.remove(p.id());
			b = appear(level, p, from);
			b.comesHome();
		}
		// Somebody may have built something where they used to sit.
		if (!b.idle || b.home == null || !Spots.standable(level, BlockPos.containing(b.home))) b.home = place(level, at);
		b.idle = true;
		b.busy(p.job().flatMap(Job::errand).map(Errands::item).orElse(null));
	}

	private static Vec3 place(ServerLevel level, BlockPos home) {
		Vec3 spot = Spots.stand(level, home, 3, 5);
		if (spot == null) spot = Spots.stand(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home), 5, 5);
		return spot == null ? Vec3.atBottomCenterOf(home) : spot;
	}

	// ---- villages ----

	/** A chunk was loaded. If a village begins in it, remember where; nothing else is looked at. */
	private static void look(ServerLevel level, LevelChunk chunk) {
		if (level.dimension() != Level.OVERWORLD || chunk.getAllStarts().isEmpty()) return;
		var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		for (Map.Entry<net.minecraft.world.level.levelgen.structure.Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
			StructureStart s = e.getValue();
			if (!s.isValid() || s.getPieces().isEmpty() || !structures.wrapAsHolder(e.getKey()).is(StructureTags.VILLAGE)) continue;
			// The first piece is the square with the bell.
			int houses = (int) s.getPieces().stream().filter(x -> x instanceof PoolElementStructurePiece j && j.getElement().toString().contains("/houses/")).count(), wide = Math.max(s.getBoundingBox().getXSpan(), s.getBoundingBox().getZSpan()) / 2;
			found(chunk.getPos().x + " " + chunk.getPos().z, s.getPieces().getFirst().getBoundingBox().getCenter(), houses, wide);
		}
	}

	/** There is a village. Once somebody is near it gets its people, if it does not have them yet. */
	public static void found(String name, BlockPos middle, int houses, int wide) { FOUND.put(name, new Town(middle, Village.size(houses), Math.clamp(wide, 24, 48))); }

	private static boolean visited(ServerLevel level, BlockPos middle) { return level.isPositionEntityTicking(middle) && level.players().stream().anyMatch(p -> p.distanceToSqr(middle.getX(), p.getY(), middle.getZ()) < 96 * 96); }

	/** People move into villages that have none yet, or too few from an older world, once somebody is near and can meet them. */
	private static void settle(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (Map.Entry<String, Town> e : List.copyOf(FOUND.entrySet())) {
			if (TOWNS.get(server).containsKey(e.getKey())) { FOUND.remove(e.getKey()); continue; }
			Town v = e.getValue();
			if (!visited(level, v.middle)) continue;
			fill(level, v.middle, v.wide, v.people);
			int there = belong(server, v.middle).size();
			if (there == 0) continue;
			FOUND.remove(e.getKey());
			Map<String, Town> towns = new HashMap<>(TOWNS.get(server));
			// If there was not room for all of them it stays at that.
			towns.put(e.getKey(), new Town(v.middle, Math.min(there, v.people), v.wide));
			TOWNS.set(server, Map.copyOf(towns));
			if (VILLAGES.get(server).contains(e.getKey())) continue;
			List<String> known = new ArrayList<>(VILLAGES.get(server));
			known.add(e.getKey());
			VILLAGES.set(server, List.copyOf(known));
		}
	}

	/** Somebody has moved away with a player some days ago: a new one takes the free place. */
	private static void refill(MinecraftServer server) {
		for (Town v : TOWNS.get(server).values()) if (visited(server.overworld(), v.middle)) fill(server.overworld(), v.middle, v.wide, v.people);
	}

	/** Who belongs to the village around a place. Two villages are never nearer than 128 blocks. */
	private static List<Person> belong(MinecraftServer server, BlockPos middle) {
		long now = Clock.now(server);
		return PEOPLE.get(server).values().stream().filter(p -> p.belongs(now) && p.village().dimension() == Level.OVERWORLD && Math.abs(p.village().pos().getX() - middle.getX()) < 64 && Math.abs(p.village().pos().getZ() - middle.getZ()) < 64).toList();
	}

	/** Lets new people move into a village until so many belong there, each with a place and if possible a trade of their own. Nobody who is there already is touched. Returns the new ones. */
	public static List<Person> fill(ServerLevel level, BlockPos middle, int wide, int most) {
		List<Person> there = belong(level.getServer(), middle), all = new ArrayList<>();
		if (there.size() >= most) return all;
		BlockPos ground = middle.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.getX(), middle.getZ()));
		List<BlockPos> taken = new ArrayList<>(there.stream().map(p -> p.village().pos()).toList());
		for (Trade t : Village.trades(there.stream().map(Person::trade).toList(), most - there.size(), new java.util.Random(level.random.nextLong()))) {
			BlockPos spot = Spots.inTheVillage(level, ground, wide, taken, t, level.random);
			if (spot == null) continue;
			taken.add(spot);
			all.add(join(level.getServer(), GlobalPos.of(level.dimension(), spot), t, level.random));
		}
		return all;
	}

	/** So many new people around the middle of a village, whoever lives there already. */
	public static List<Person> people(ServerLevel level, BlockPos middle, int count) { return fill(level, middle, 28, belong(level.getServer(), middle).size() + count); }
}
