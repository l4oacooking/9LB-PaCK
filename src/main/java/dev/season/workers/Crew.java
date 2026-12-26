package dev.season.workers;

import com.mojang.serialization.Codec;
import dev.season.api.Clock;
import dev.season.api.Give;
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
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/** Everybody who works in this world: where they live, where they are right now, and who gives them a body. */
public final class Crew {
	private static final Store<Map<UUID, Person>> PEOPLE = new Store<>("workers_people", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Person.CODEC), Map::of);
	/** Villages that have their people already, by the chunk they begin in. */
	private static final Store<List<String>> VILLAGES = new Store<>("workers_villages", Codec.STRING.listOf(), List::of);
	/** Somebody who was lost is back after this. */
	private static final long LOST_FOR = 3 * Clock.DAY;
	/** How near a player must be for them to be there, and how far away before they are not. Between the two nothing changes. */
	private static final int NEAR = 80, FAR = 112;
	/** Somebody who was called stays so long, in ticks, after the last word. */
	private static final int VISIT = 3 * 60 * 20;

	/** Called by a player with the stick. */
	private static final class Visit { final UUID player; int until; boolean there; Visit(UUID player, int until) { this.player = player; this.until = until; } }
	private record Leaving(Vec3 to, int from) {}
	private record Task(int at, Runnable what) {}

	private static final Map<UUID, Worker> BODIES = new HashMap<>();
	private static final Map<UUID, Visit> VISITS = new HashMap<>();
	private static final Map<UUID, Leaving> LEAVING = new HashMap<>();
	private static final Map<UUID, Digging> DIGS = new HashMap<>();
	private static final Map<String, BlockPos> FOUND = new HashMap<>();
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

	private static void forget() { BODIES.clear(); VISITS.clear(); LEAVING.clear(); DIGS.clear(); FOUND.clear(); TASKS.clear(); KEPT.clear(); writeAt = Integer.MAX_VALUE; writeAll = false; Talk.forget(); Glows.forget(); Survey.forget(); }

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
	 * So it is written soon, too, and everybody's pockets with it, which have to be as new as the money.
	 */
	static void dug(MinecraftServer server) { writeAt = Math.min(writeAt, server.getTickCount() + 30 * 20); }

	/** Goods have left their hands. Everything is written in this tick, like every few minutes anyway, so that after a crash the goods are in exactly one place. */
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
		VISITS.remove(id);
		LEAVING.remove(id);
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

	static Worker appear(ServerLevel level, Person p, Vec3 at) {
		Worker old = body(p.id());
		if (old != null) old.discard();
		Worker b = Workers.WORKER.create(level, EntitySpawnReason.EVENT);
		b.snapTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
		b.become(p);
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

	/** They walk away and are gone once nobody looks. */
	static void leave(MinecraftServer server, UUID id) {
		VISITS.remove(id);
		Worker b = body(id);
		if (b == null) return;
		b.idle = false;
		ServerPlayer near = (ServerPlayer) b.level().getNearestPlayer(b, 40);
		Vec3 way = near == null ? new Vec3(1, 0, 0) : b.position().subtract(near.position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize();
		Vec3 to = b.position().add(way.scale(24)), ground = Spots.stand((ServerLevel) b.level(), BlockPos.containing(to), 3, 6);
		LEAVING.put(id, new Leaving(ground == null ? to : ground, server.getTickCount()));
	}

	/** Somebody calls them with the stick. Returns what to tell the player if they do not come, else null. */
	static String call(ServerPlayer player, UUID id) {
		MinecraftServer server = player.level().getServer();
		Person p = person(server, id);
		if (p == null) return "Nobody comes. Get a stick from somebody in a village.";
		long now = Clock.now(server);
		if (p.refuses(player.getUUID(), now)) return p.name() + " does not come. Still angry, for " + Clock.text(p.customer(player.getUUID()).doneUntil() - now) + ".";
		if (p.lostUntil() > now) return p.name() + " is not well. Try again in " + Clock.text(p.lostUntil() - now) + ".";
		boolean brings = p.job().filter(j -> j.customer().equals(player.getUUID()) && j.errand().filter(e -> e.waiting() > 0).isPresent()).isPresent();
		if (p.job().isPresent() && !brings) return p.name() + " is working and cannot come.";
		Visit v = VISITS.get(id);
		if (v != null && !v.player.equals(player.getUUID())) return p.name() + " is with somebody else right now.";
		LEAVING.remove(id);
		if (v == null) VISITS.put(id, v = new Visit(player.getUUID(), 0));
		v.until = server.getTickCount() + VISIT;
		return null;
	}

	static boolean visits(UUID id, UUID player) { Visit v = VISITS.get(id); return v != null && v.player.equals(player); }
	/** They have work now, so they stay. */
	static void stay(UUID id) { VISITS.remove(id); LEAVING.remove(id); }

	/** Somebody was hit. They do not hit back, they walk off. */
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
		if (visits(p.id(), player.getUUID())) { leave(server, p.id()); return; }
		if (works) return;
		Vec3 way = body.position().subtract(player.position()).multiply(1, 0, 1);
		Vec3 to = Spots.stand((ServerLevel) body.level(), BlockPos.containing(body.position().add((way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize()).scale(9))), 3, 3);
		body.act(Worker.Act.STAND);
		if (to != null) body.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
	}

	/** Something beyond this world took them. They are back after some days, and whoever has paid gets their money. */
	static void lost(MinecraftServer server, Worker body) {
		Person p = person(server, body.person);
		body.discard();
		if (p == null) return;
		stop(server, p, p.name() + " had an accident.");
		save(server, person(server, p.id()).lost(Clock.now(server) + LOST_FOR));
	}

	// ---- the end of a job ----

	/** Finished, or as far as it goes. What was not done is paid back. */
	static void done(MinecraftServer server, Person p, Job job) {
		long back = end(server, p, job);
		tell(server, job.customer(), p.name() + (job.dig().isPresent() ? " is done" : " was here"), job.dig().isPresent() ? Digging.result(job, back)
			: job.errand().map(e -> e.count() + " " + Errands.title(e) + (job.chest().isPresent() ? " in your chest." : " for you.")).orElse(""));
		job.dig().filter(d -> d.dug() >= 2000).ifPresent(d -> News.publish(server, String.format(java.util.Locale.ROOT, "%s digs %,d blocks", p.name(), d.dug()),
			"The hole belongs to " + Players.name(server, job.customer()) + ". Nobody knows what it is for. " + p.name() + " says: \"Nor do I.\"", tool(p.trade())));
	}

	/** The customer takes the goods out of their hands. */
	static void took(MinecraftServer server, Person p, Job job, ServerPlayer player) {
		// First it is no longer theirs, then the player has it.
		end(server, p, job);
		job.pack().forEach(x -> Give.to(player, x));
	}

	/** Nobody came for the goods, so they are sent. The customer finds them in their pockets, also when they are away for long. */
	static void send(MinecraftServer server, Person p, Job job) {
		end(server, p, job);
		job.pack().forEach(x -> Give.to(server, job.customer(), x));
		tell(server, job.customer(), p.name() + " could not wait any longer", "Your " + job.errand().map(Errands::title).orElse("order") + " was sent to you. Look into your pockets.");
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
		if (b != null) { b.loaded(false); b.hold(tool(p.trade())); b.face(Mood.HAPPY, 200); }
		leave(server, p.id());
		return back;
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
		// Goods that were not brought yet were not delivered at all.
		long back = job.dig().map(d -> Wages.refund(job.paid(), d.done(), d.total())).orElse(job.errand().filter(Job.Errand::back).isPresent() ? 0 : job.paid());
		save(server, p.with((Job) null));
		job.pack().forEach(s -> Give.to(server, job.customer(), s));
		if (back > 0) Money.earn(server, job.customer(), back, Money.Source.REFUND, p.name() + ": work not done");
		Worker b = body(p.id());
		lay(p.id(), b);
		tell(server, job.customer(), why, back > 0 ? Money.text(back) + " back for what was not done." : "Everything was paid and delivered.");
		if (b != null) { b.loaded(false); b.hold(tool(p.trade())); leave(server, p.id()); }
	}

	// ---- time ----

	private static void tick(MinecraftServer server) {
		int t = server.getTickCount();
		if (!TASKS.isEmpty()) { List<Task> due = TASKS.stream().filter(x -> x.at <= t).toList(); TASKS.removeAll(due); due.forEach(x -> x.what.run()); }
		for (UUID id : List.copyOf(LEAVING.keySet())) walkOff(server, id, t);
		for (UUID id : List.copyOf(VISITS.keySet())) visit(server, id, t);
		for (Person p : PEOPLE.get(server).values()) p.job().ifPresent(job -> { if (job.dig().isPresent()) { if (!LEAVING.containsKey(p.id())) DIGS.computeIfAbsent(p.id(), k -> new Digging()).tick(server, p, job); } else if (!VISITS.containsKey(p.id())) Errands.tick(server, p, job); });
		write(server);
		Talk.tick(server);
		if (t % 10 == 0) Glows.tell(server);
		if (t % 20 != 0) return;
		for (Person p : PEOPLE.get(server).values()) presence(server, p);
		if (!FOUND.isEmpty()) settle(server);
		if (t % 100 == 0) Glows.check(server);
	}

	private static void walkOff(MinecraftServer server, UUID id, int t) {
		Leaving l = LEAVING.get(id);
		Worker b = body(id);
		Person p = person(server, id);
		// New work: they turn round, if it is not somewhere else.
		if (b == null || p == null || p.job().filter(j -> j.dig().isPresent() ? Digging.near(j, b) : j.errand().filter(e -> e.back() && e.waiting() == 0).isPresent()).isPresent()) { LEAVING.remove(id); return; }
		boolean there = b.go(l.to, 2, 1.1);
		boolean unseen = t % 5 == 0 && !Spots.seen((ServerLevel) b.level(), b.position()) && t - l.from > 60;
		if (there || unseen || t - l.from > 240) { LEAVING.remove(id); if (!unseen) b.poof(); b.discard(); }
	}

	private static void visit(MinecraftServer server, UUID id, int t) {
		Visit v = VISITS.get(id);
		Person p = person(server, id);
		ServerPlayer player = Players.online(server, v.player);
		if (p == null || player == null || !player.isAlive() || player.isSpectator() || dev.season.api.Away.is(player) || t > v.until || p.job().filter(j -> j.dig().isPresent()).isPresent()) { leave(server, id); return; }
		ServerLevel level = player.level();
		Worker b = body(id);
		if (b != null && (b.level() != level || b.distanceToSqr(player) > 48 * 48)) {
			if (v.there) { leave(server, id); return; }
			b.poof();
			b.discard();
			b = null;
		}
		if (b == null) { appear(level, p, Spots.unseen(level, player.position(), 9, 16, level.random)).loaded(p.job().isPresent()); return; }
		b.idle = false;
		if (Talk.with(player, id)) v.until = t + VISIT;
		double far = b.distanceTo(player);
		if (!v.there || far > 7) {
			if (!b.go(player.position(), 2.8, 1.15)) { if (v.there) v.there = false; return; }
			if (!v.there) { v.there = true; b.yes(0.9f + level.random.nextFloat() * 0.2f); b.face(Mood.HAPPY, 100); }
		}
		b.getLookControl().setLookAt(player, 30, 30);
	}

	/** Gives somebody a body where they are if a player is near, and takes it away when all are gone. */
	private static void presence(MinecraftServer server, Person p) {
		if (VISITS.containsKey(p.id()) || LEAVING.containsKey(p.id()) || p.lostUntil() > Clock.now(server)) return;
		boolean waits = p.job().flatMap(Job::errand).filter(e -> e.waiting() > 0).isPresent();
		if (p.job().isPresent() && !waits) return;
		GlobalPos at = waits ? Errands.goal(p, p.job().get()) : p.home();
		ServerLevel level = server.getLevel(at.dimension());
		if (level == null) return;
		Worker b = body(p.id());
		double least = level.players().stream().filter(x -> !x.isSpectator()).mapToDouble(x -> x.distanceToSqr(Vec3.atCenterOf(at.pos()))).min().orElse(Double.MAX_VALUE);
		if (b == null) {
			if (least > NEAR * NEAR || !level.isPositionEntityTicking(at.pos())) return;
			Vec3 spot = Spots.stand(level, at.pos(), 3, 5);
			b = appear(level, p, spot == null ? Vec3.atBottomCenterOf(at.pos()) : spot);
		} else if (least > FAR * FAR || b.level() != level) { b.discard(); return; }
		if (!b.idle || b.home == null != waits) {
			b.idle = true;
			Vec3 spot = Spots.stand(level, at.pos(), 3, 5);
			// Without a home they stay on the spot, which is what somebody with a heavy sack does.
			b.home = waits ? null : spot == null ? Vec3.atBottomCenterOf(at.pos()) : spot;
			b.loaded(waits);
		}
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
			FOUND.put(chunk.getPos().x + " " + chunk.getPos().z, s.getPieces().getFirst().getBoundingBox().getCenter());
		}
	}

	/** People move into villages that have none yet, once somebody is near and can meet them. */
	private static void settle(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (Map.Entry<String, BlockPos> e : List.copyOf(FOUND.entrySet())) {
			if (VILLAGES.get(server).contains(e.getKey())) { FOUND.remove(e.getKey()); continue; }
			BlockPos middle = e.getValue();
			if (!level.isPositionEntityTicking(middle) || level.players().stream().noneMatch(p -> p.distanceToSqr(middle.getX(), p.getY(), middle.getZ()) < 96 * 96)) continue;
			if (people(level, middle, 1 + level.random.nextInt(3)).isEmpty()) continue;
			FOUND.remove(e.getKey());
			List<String> known = new ArrayList<>(VILLAGES.get(server));
			known.add(e.getKey());
			VILLAGES.set(server, List.copyOf(known));
		}
	}

	/** Finds places by the road around the middle of a village and lets so many people live there. */
	public static List<Person> people(ServerLevel level, BlockPos middle, int count) {
		BlockPos ground = middle.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.getX(), middle.getZ()));
		List<Person> all = new ArrayList<>();
		List<BlockPos> taken = new ArrayList<>();
		int first = level.random.nextInt(Trade.values().length);
		for (int i = 0; i < count; i++) {
			BlockPos spot = Spots.byTheRoad(level, ground, taken, level.random);
			if (spot == null) continue;
			taken.add(spot);
			// Steps of one through the list: never two of the same trade in one village.
			all.add(join(level.getServer(), GlobalPos.of(level.dimension(), spot), Trade.of(first + i), level.random));
		}
		return all;
	}
}
