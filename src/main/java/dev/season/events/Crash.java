package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** A light falls from the sky and leaves a smoking crate with a slow lock. No block is changed: the crate is an entity, and everything about it is in here. */
public final class Crash implements Happening {
	/** 20 seconds in the air, then half an hour on the ground. */
	private static final long FALLS = 20 * Clock.SECOND, STAYS = 30 * Clock.MINUTE, SMOKES = 12 * Clock.SECOND;
	private static final int NEAR = 300, FAR = 800;
	/** From here on the compass knows the exact place. */
	private static final double SEEN = 110;
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, dev.season.Season.id("events/crash"));

	/** @param area what the compass shows from afar @param lock ticks at the lock for everybody who tries @param loot what is still inside after it was opened @param gone when the empty crate falls apart, 0 = not yet */
	public record Run(BlockPos at, BlockPos area, long lands, long ends, boolean landed, Map<UUID, Integer> lock, Optional<UUID> winner, List<ItemStack> loot, long gone) {
		public static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("at").forGetter(Run::at), BlockPos.CODEC.fieldOf("area").forGetter(Run::area), Codec.LONG.fieldOf("lands").forGetter(Run::lands),
			Codec.LONG.fieldOf("ends").forGetter(Run::ends), Codec.BOOL.optionalFieldOf("landed", false).forGetter(Run::landed), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("lock", Map.of()).forGetter(Run::lock),
			UUIDUtil.STRING_CODEC.optionalFieldOf("winner").forGetter(Run::winner), ItemStack.CODEC.listOf().optionalFieldOf("loot", List.of()).forGetter(Run::loot), Codec.LONG.optionalFieldOf("gone", 0L).forGetter(Run::gone)).apply(i, Run::new));
		Run land(BlockPos where) { return new Run(where, area, lands, ends, true, lock, winner, loot, gone); }
		Run turned(Map<UUID, Integer> l) { return new Run(at, area, lands, ends, landed, l, winner, loot, gone); }
		Run open(UUID who, List<ItemStack> l) { return new Run(at, area, lands, ends, landed, Map.of(), Optional.of(who), List.copyOf(l), 0); }
		public Run left(List<ItemStack> l, long g) { return new Run(at, area, lands, ends, landed, lock, winner, List.copyOf(l), g); }
	}

	private static final Store<Optional<Run>> RUN = new Store<>("events_crash", Run.CODEC.optionalFieldOf("run").codec(), Optional::empty);

	/** The place that is being looked at, and how many were no good. */
	private Route.Spot spot;
	private int tries, beat;
	private CrateEntity crate;

	@Override public void forget() { crate = null; spot = null; tries = 0; }
	@Override public boolean running(MinecraftServer server) { return RUN.get(server).isPresent(); }

	@Override public Boolean begin(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (spot == null) {
			if (tries++ > 40 || Director.outside(server).isEmpty()) { tries = 0; return false; }
			Route.Spot s = Route.spot(Director.RANDOM, Director.middle(server), NEAR, FAR, Director.closed(server, 24));
			if (s == null || Director.wet(level, s.x(), s.z()) || !Director.inside(level, s.x(), s.z())) return null;
			spot = s;
		}
		ChunkPos chunk = new ChunkPos(BlockPos.containing(spot.x(), 0, spot.z()));
		// Loads, or makes, the land in the background; the game goes on meanwhile.
		level.getChunkSource().addTicketWithRadius(Events.LOOK, chunk, 0);
		if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return null;
		BlockPos at = ground(level, (int) spot.x(), (int) spot.z());
		spot = null;
		if (at == null) return null;
		tries = 0;
		start(server, at);
		return true;
	}

	/** Dry, flat land under the open sky, or null. */
	private static BlockPos ground(ServerLevel level, int x, int z) {
		BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		if (at.getY() < level.getSeaLevel() - 4 || !level.getFluidState(at.below()).isEmpty() || !level.getBlockState(at.below()).isCollisionShapeFullBlock(level, at.below())) return null;
		return at;
	}

	public static void start(MinecraftServer server, BlockPos at) {
		long now = Clock.now(server);
		BlockPos area = at.offset(Director.RANDOM.nextInt(61) - 30, 0, Director.RANDOM.nextInt(61) - 30);
		RUN.set(server, Optional.of(new Run(at, area, now + FALLS, now + FALLS + STAYS, false, Map.of(), Optional.empty(), List.of(), 0)));
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			boolean here = p.level() == server.overworld() && !Away.is(p);
			Notify.send(p, Reporter.APP, "Something is falling from the sky!", here ? Math.round(Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(at))) / 10) * 10 + " blocks " + Bearing.name(p.getX(), p.getZ(), at.getX(), at.getZ()) + ". First come, first served."
				: "It comes down in the overworld. First come, first served.");
		}
	}

	@Override public void tick(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		ServerLevel level = server.overworld();
		long now = Clock.now(server);
		if (now < run.lands) return;
		if (run.winner.isEmpty() && now >= run.ends) {
			Notify.all(server, Reporter.APP, "The crate has burned down", "Nobody opened it in time.");
			Reporter.write(server, "crash.lost", 50, "crash", null, Map.of(), "crash", null);
			clear(server, level);
			return;
		}
		if (!level.isPositionEntityTicking(run.at)) {
			// Whoever opened it gets what is still inside, even if everybody has left.
			if (run.winner.isPresent() && now >= run.ends) stop(server);
			return;
		}
		if (!run.landed) {
			// The land may look different than when the place was chosen.
			BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, run.at);
			RUN.set(server, Optional.of(run = run.land(at)));
			// Whoever comes by ten minutes later finds it smoking quietly.
			if (now - run.lands < 3 * Clock.SECOND) {
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.getX() + .5, at.getY() + 1, at.getZ() + .5, 2, 1, .5, 1, 0);
				level.playSound(null, at, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.AMBIENT, 6, .6f);
			}
		}
		if (crate == null || crate.isRemoved()) {
			crate = new CrateEntity(Events.CRATE, level);
			crate.snapTo(run.at.getX() + .5, run.at.getY(), run.at.getZ() + .5, (run.at.getX() * 37 + run.at.getZ() * 17) % 360, 0);
			if (!level.addFreshEntity(crate)) { crate = null; return; }
		}
		if (run.winner.isEmpty()) pick(server, level, run); else empty(server, level, run, now);
	}

	private void pick(MinecraftServer server, ServerLevel level, Run run) {
		List<UUID> beside = new ArrayList<>();
		for (ServerPlayer p : level.players()) if (p.isAlive() && !p.isSpectator() && !Away.is(p) && p.distanceTo(crate) <= CrateEntity.BESIDE) beside.add(p.getUUID());
		Map<UUID, Integer> turned = Lock.turn(run.lock, beside);
		if (turned != run.lock) RUN.set(server, Optional.of(run.turned(turned)));
		crate.show(Lock.furthest(turned), beside.size() > 1, false);
		if (beside.size() == 1 && level.getGameTime() % 12 == 0) level.playSound(null, crate.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, .5f, .7f + Lock.furthest(turned) / (float) Lock.NEEDED);
		UUID who = Lock.opened(turned);
		if (who == null) return;
		RUN.set(server, Optional.of(run.open(who, loot(level, run.at))));
		crate.show(Lock.NEEDED, false, true);
		level.playSound(null, crate.blockPosition(), SoundEvents.VAULT_OPEN_SHUTTER, SoundSource.BLOCKS, 1.4f, .8f);
		String name = Players.name(server, who);
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers()))
			Notify.send(p, Reporter.APP, p.getUUID().equals(who) ? "The lock is open!" : name + " has opened the crate", p.getUUID().equals(who) ? "Everything in it is yours, if you are quick." : "More about it in the next newspaper.");
		Reporter.write(server, "crash.open", 75, "crash", who, Map.of(), "crash", null);
	}

	public static List<ItemStack> loot(ServerLevel level, BlockPos at) {
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at)).create(LootContextParamSets.CHEST);
		List<ItemStack> out = new ArrayList<>(level.getServer().reloadableRegistries().getLootTable(LOOT).getRandomItems(params));
		for (int i = 0, n = 3 + Director.RANDOM.nextInt(3); i < n; i++) out.add(PurseItem.of(80 + Director.RANDOM.nextInt(12) * 10));
		java.util.Collections.shuffle(out, Director.RANDOM);
		return out;
	}

	/** One thing after the other jumps out, then the crate falls apart. */
	private void empty(MinecraftServer server, ServerLevel level, Run run, long now) {
		crate.show(Lock.NEEDED, false, true);
		if (run.loot.isEmpty()) {
			if (run.gone == 0) RUN.set(server, Optional.of(run.left(List.of(), now + SMOKES)));
			else if (now >= run.gone) {
				level.sendParticles(ParticleTypes.LARGE_SMOKE, crate.getX(), crate.getY() + .6, crate.getZ(), 40, .5, .5, .5, .03);
				level.playSound(null, crate.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.2f, .7f);
				clear(server, level);
			}
			return;
		}
		if (++beat % 9 != 0) return;
		List<ItemStack> rest = new ArrayList<>(run.loot);
		ItemEntity e = new ItemEntity(level, crate.getX(), crate.getY() + 1.2, crate.getZ(), rest.removeFirst().copy());
		double a = level.random.nextDouble() * Math.PI * 2;
		e.setDeltaMovement(Math.cos(a) * .16, .32, Math.sin(a) * .16);
		e.setPickUpDelay(12);
		if (!level.addFreshEntity(e)) return;
		RUN.set(server, Optional.of(run.left(rest, 0)));
		level.playSound(null, crate.blockPosition(), SoundEvents.VAULT_EJECT_ITEM, SoundSource.BLOCKS, 1, .9f + level.random.nextFloat() * .3f);
		level.sendParticles(ParticleTypes.FLAME, crate.getX(), crate.getY() + 1.1, crate.getZ(), 6, .2, .1, .2, .04);
	}

	private void clear(MinecraftServer server, ServerLevel level) {
		RUN.set(server, Optional.empty());
		if (crate != null) crate.discard();
		crate = null;
		level.getEntities(Events.CRATE, e -> true).forEach(net.minecraft.world.entity.Entity::discard);
	}

	/** What is still inside belongs to whoever has opened it, wherever they are. */
	@Override public void stop(MinecraftServer server) {
		Run run = RUN.get(server).orElse(null);
		clear(server, server.overworld());
		if (run != null) run.winner.ifPresent(who -> run.loot.forEach(s -> Give.to(server, who, s)));
	}

	@Override public Events.Now now(MinecraftServer server, ServerPlayer p) {
		Run run = RUN.get(server).orElseThrow();
		long now = Clock.now(server), falls = Math.max(0, run.lands - now);
		boolean here = p.level() == server.overworld(), near = here && Math.hypot(p.getX() - run.at.getX(), p.getZ() - run.at.getZ()) < SEEN || falls > 0;
		String line = falls > 0 ? "It is still in the air" : run.winner.isPresent() ? Players.name(server, run.winner.get()) + " has opened it" : "Stand beside it for 45 seconds, alone";
		return new Events.Now("crash", near ? run.at : run.area, near, Math.max(0, run.ends - now), falls, line, List.of(), Reporter.unread(p));
	}

	/** For tests. */
	public static Optional<Run> run(MinecraftServer server) { return RUN.get(server); }
	public static void put(MinecraftServer server, Run run) { RUN.set(server, Optional.of(run)); }
}
