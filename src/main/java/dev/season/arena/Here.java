package dev.season.arena;

import dev.season.api.Players;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The land for a game that is played right where everybody is. It keeps the {@link Mirror} growing around everybody, also while they walk, and looks for a place for whoever cannot start where they are:
 * people in another dimension come out near the spawn point, and people who are much too far away for the game come nearer.
 */
final class Here implements Land {
	/** Far enough that people do not see the edge of what is there; the rest comes within the next seconds, and until then they still see the real land. */
	private static final int AROUND = 7, AROUND_SPOT = 2;
	/** What has to be there before anybody can go in. */
	private static final int NEEDED = 2;
	/** People land so many blocks around the spawn point. */
	static final int SPAWN = 60;
	/** So many different places are tried before a bad one is taken. */
	private static final int TRIES = 16;
	/** Nobody falls further than this at the start. */
	private static final int STEP = 3;
	private static final int EVERYWHERE = 29_000_000;

	/** Where somebody starts who cannot start where they are. */
	private static final class Landing {
		/** Near the spawn point, or else so far from the others as the game wants it. */
		final boolean spawn;
		int x, z, tries;
		/** Null until the land there is ready and somebody can stand on it. */
		BlockPos ground;
		Landing(boolean spawn) { this.spawn = spawn; }
	}

	private final MinecraftServer server;
	private final Mirror mirror;
	private final Game.Reach reach;
	private final Supplier<? extends Collection<UUID>> players, drawn;
	private final Map<UUID, Landing> landings = new HashMap<>();
	private final Set<ChunkPos> homes = new HashSet<>();
	private BlockPos center;
	private int ticks, radius = EVERYWHERE;
	/** Everybody is waiting for it now. */
	boolean hurry;

	/** @param players who plays, asked again and again, because that changes until it starts @param drawn whom the others are after */
	Here(MinecraftServer server, Game game, Supplier<? extends Collection<UUID>> players, Supplier<? extends Collection<UUID>> drawn) {
		this.server = server;
		this.players = players;
		this.drawn = drawn;
		reach = game.reach();
		mirror = Mirror.open(server);
	}

	@Override public Game.Field field() { return Game.Field.HERE; }
	@Override public ServerLevel level() { return mirror.level; }
	@Override public BlockPos center() { return center; }
	@Override public int radius() { return radius; }
	/** The round lets a border close in from here. */
	void radius(int blocks) { radius = blocks; }
	@Override public int percent() { int all = mirror.size() + mirror.waiting(); return all == 0 ? 0 : 100 * mirror.size() / all; }

	private List<ServerPlayer> online() { return players.get().stream().map(u -> Players.online(server, u)).filter(Objects::nonNull).toList(); }
	private static ChunkPos chunk(double x, double z) { return new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4); }

	@Override public boolean ready() {
		List<ServerPlayer> all = online();
		if (ticks++ % 10 == 0) look(all);
		mirror.grow(hurry ? 4 : 1);
		boolean there = !all.isEmpty();
		for (ServerPlayer p : all) {
			Landing l = landings.get(p.getUUID());
			if (l != null) { if (l.ground == null) search(l, all); there &= l.ground != null; }
			else there &= p.level() == mirror.real && mirror.there(p.chunkPosition(), NEEDED);
		}
		if (there) center = middle(all);
		return there;
	}

	/** Who has to be put somewhere else, and which land is needed for all of them. */
	private void look(List<ServerPlayer> all) {
		landings.keySet().retainAll(all.stream().map(ServerPlayer::getUUID).toList());
		// First those in another dimension, because one of them may be the one the others are measured from.
		for (ServerPlayer p : all) {
			boolean away = p.level() != mirror.real;
			Landing l = landings.get(p.getUUID());
			if (away && l == null) landings.put(p.getUUID(), fresh(new Landing(true), null));
			else if (!away && l != null && l.spawn) landings.remove(p.getUUID());
		}
		List<Vec3> from = anchors(all);
		for (ServerPlayer p : all) {
			UUID who = p.getUUID();
			if (drawn.get().contains(who)) continue;
			boolean away = p.level() != mirror.real;
			Landing l = landings.get(who);
			// Without help they would start here.
			Vec3 at = away ? spawn() : p.position(), next = nearest(from, at);
			if (flat(at, next) <= reach.far()) { if (l != null && !l.spawn) { if (away) landings.put(who, fresh(new Landing(true), null)); else landings.remove(who); } }
			else if (l == null || l.spawn) landings.put(who, fresh(new Landing(false), next));
			else {
				// The others have moved on since this place was chosen.
				double now = flat(new Vec3(l.x, 0, l.z), nearest(from, new Vec3(l.x, 0, l.z)));
				if (now < reach.to() * .6 || now > (reach.to() + reach.far()) / 2.0) fresh(l, next);
			}
		}
		Set<ChunkPos> around = new LinkedHashSet<>(), spots = new LinkedHashSet<>();
		for (ServerPlayer p : all) { Landing l = landings.get(p.getUUID()); if (l == null) around.add(p.chunkPosition()); else spots.add(chunk(l.x, l.z)); }
		mirror.around(spots, AROUND_SPOT, around, Math.clamp(server.getPlayerList().getViewDistance(), NEEDED, AROUND));
	}

	private Vec3 spawn() {
		var s = server.getRespawnData();
		return Vec3.atBottomCenterOf(s.dimension() == Level.OVERWORLD ? s.pos() : BlockPos.ZERO);
	}
	/** Where they start, as far as that is known. */
	private Vec3 where(ServerPlayer p) { Landing l = landings.get(p.getUUID()); return l == null ? p.position() : new Vec3(l.x + .5, l.ground == null ? spawn().y : l.ground.getY() + 1, l.z + .5); }
	/** From where it is measured who is too far away. */
	private List<Vec3> anchors(List<ServerPlayer> all) {
		List<Vec3> run = all.stream().filter(p -> drawn.get().contains(p.getUUID())).map(this::where).toList();
		if (!run.isEmpty()) return run;
		// Where people really are, or the middle would run after those who are put nearer.
		List<Vec3> at = all.stream().map(p -> p.level() == mirror.real ? p.position() : where(p)).toList();
		return List.of(new Vec3(Spots.median(at.stream().map(v -> v.x).toList()), 0, Spots.median(at.stream().map(v -> v.z).toList())));
	}
	private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
	private static Vec3 nearest(List<Vec3> all, Vec3 at) { return all.stream().min(Comparator.comparingDouble(v -> flat(v, at))).orElse(at); }

	/** Another place for it to try. @param from only for those that are not near the spawn point */
	private Landing fresh(Landing l, Vec3 from) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		// Spread over the whole circle and not mostly in its middle; the last blocks are for the search.
		double a = random.nextDouble() * 2 * Math.PI, r = l.spawn ? Math.sqrt(random.nextDouble()) * (SPAWN - 12) : reach.to() * (.85 + .3 * random.nextDouble());
		Vec3 mid = l.spawn ? spawn() : from;
		l.x = Mth.floor(mid.x + Math.cos(a) * r);
		l.z = Mth.floor(mid.z + Math.sin(a) * r);
		l.ground = null;
		return l;
	}

	private void search(Landing l, List<ServerPlayer> all) {
		if (!mirror.there(chunk(l.x, l.z), 1)) return;
		l.ground = safe(level(), l.x, l.z, 8);
		if (l.ground != null) { l.x = l.ground.getX(); l.z = l.ground.getZ(); return; }
		if (++l.tries >= TRIES) { l.ground = Fields.stand(level(), l.x, l.z, 8); return; }
		fresh(l, l.spawn ? null : nearest(anchors(all), new Vec3(l.x, 0, l.z)));
		// The land there is asked for in the next tick.
		ticks = 0;
	}

	/** The middle of those who are drawn, or of everybody: where the border closes in. */
	private BlockPos middle(List<ServerPlayer> all) {
		List<Vec3> at = anchors(all);
		int x = Mth.floor(Spots.median(at.stream().map(v -> v.x).toList())), z = Mth.floor(Spots.median(at.stream().map(v -> v.z).toList()));
		return new BlockPos(x, Mth.floor(nearest(all.stream().map(this::where).toList(), new Vec3(x, 0, z)).y) - 1, z);
	}

	/** The real world is saved and everybody's pockets are done: the copy begins to live. Returns where each of them starts. */
	Map<UUID, Body.Spot> begin(List<ServerPlayer> all) {
		mirror.begin();
		Map<UUID, Body.Spot> starts = new HashMap<>();
		for (ServerPlayer p : all) {
			Landing l = landings.get(p.getUUID());
			// Somebody may have built something there in the last seconds.
			BlockPos g = l == null || l.ground == null ? null : safe(level(), l.x, l.z, 8);
			starts.put(p.getUUID(), new Body.Spot(level(), l != null && l.ground != null ? Vec3.atBottomCenterOf(g == null ? l.ground : g).add(0, 1, 0) : down(level(), p), p.getYRot(), p.getXRot()));
		}
		center = middle(all);
		return starts;
	}
	/** Everybody is in and has land of their own around them. What stays are the places they come back to when they fall. */
	void settled(Collection<Body.Spot> starts) { mirror.letGo(starts.stream().map(s -> chunk(s.at().x, s.at().z)).toList()); }

	/** It is over in some seconds: the real land around these places gets ready, so that nobody has to wait for it. */
	void goingHome(Collection<Body.Spot> spots) {
		for (Body.Spot s : spots) if (s.level() == mirror.real && homes.add(chunk(s.at().x, s.at().z))) mirror.real.getChunkSource().addTicketWithRadius(Fields.TICKET, chunk(s.at().x, s.at().z), AROUND - 2);
	}

	@Override public void close() {
		for (ChunkPos c : homes) mirror.real.getChunkSource().removeTicketWithRadius(Fields.TICKET, c, AROUND - 2);
		homes.clear();
		mirror.close();
	}

	// ---- places to stand

	private static boolean loaded(ServerLevel level, int x, int z) { return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null; }

	/** Solid ground under the open sky close to this place: no water, no tree, no roof and no bridge. Null if there is none. Never makes or loads land. */
	static BlockPos safe(ServerLevel level, int x, int z, int search) {
		for (int r = 0; r <= search; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
			if (Math.max(Math.abs(dx), Math.abs(dz)) != r || !loaded(level, x + dx, z + dz)) continue;
			BlockPos g = Fields.ground(level, x + dx, z + dz);
			if (g.getY() < level.getMinY() + STEP || Fields.kind(level, g) != Spots.Kind.SOLID || !level.getWorldBorder().isWithinBounds(g)) continue;
			boolean firm = true;
			for (int down = 1; down <= STEP; down++) firm &= Fields.kind(level, g.below(down)) == Spots.Kind.SOLID;
			// A wall right beside them is fine, a pillar in the water is not.
			int steps = 0;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				int nx = g.getX() + d.getStepX(), nz = g.getZ() + d.getStepZ();
				if (loaded(level, nx, nz) && Math.abs(Fields.ground(level, nx, nz).getY() - g.getY()) <= 1) steps++;
			}
			if (firm && steps >= 2) return g;
		}
		return null;
	}

	/** Where somebody comes back to who has no ground under their feet now, or null: nobody shall fall to death at home because a game has ended. */
	static Body.Spot landing(ServerPlayer p) {
		Vec3 at = p.position(), to = p.isPassenger() ? at : down(p.level(), p);
		return to == at ? null : new Body.Spot(p.level(), to, p.getYRot(), p.getXRot());
	}

	/** Exactly where they stand, or, for whoever flies or falls, on the ground below. */
	static Vec3 down(ServerLevel level, ServerPlayer p) {
		Vec3 at = p.position();
		if (p.onGround() || p.isInWater() || p.onClimbable()) return at;
		BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
		for (int y = Mth.floor(at.y); y >= level.getMinY(); y--) {
			Spots.Kind k = Fields.kind(level, b.set(Mth.floor(at.x), y, Mth.floor(at.z)));
			if (k == Spots.Kind.FREE) continue;
			if (level.getFluidState(b).is(FluidTags.WATER)) return at.y - y <= STEP ? at : new Vec3(at.x, y, at.z);
			if (k == Spots.Kind.LIQUID) break;
			double top = y + level.getBlockState(b).getCollisionShape(level, b).max(Direction.Axis.Y);
			return at.y - top <= STEP ? at : new Vec3(at.x, top, at.z);
		}
		// Lava, fire or nothing at all.
		BlockPos g = safe(level, Mth.floor(at.x), Mth.floor(at.z), 48);
		return g == null ? at : Vec3.atBottomCenterOf(g).add(0, 1, 0);
	}
}
