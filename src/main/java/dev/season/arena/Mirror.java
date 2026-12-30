package dev.season.arena;

import dev.season.Season;
import dev.season.arena.mixin.ChunkMapAccess;
import dev.season.arena.mixin.EntitiesAccess;
import dev.season.arena.mixin.EntityStorageAccess;
import dev.season.arena.mixin.LevelAccess;
import dev.season.arena.mixin.ServerAccess;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.Util;
import net.minecraft.world.RandomSequences;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The world everybody plays in, a second time: the same land at the same place, with every house, every chest and every animal, made piece by piece while people still walk around in the real one.
 * Where Minecraft would read a piece of land from the disk, this gives it a copy of the real one: from memory if it is loaded there, else from the real files, else it is made in the same way as at home.
 * The real world is only ever read. What happens in here is kept in a folder of its own for as long as the match lasts, and is gone with the next start of the server.
 */
public final class Mirror {
	static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, Season.id("arena_here"));
	/** How Minecraft calls the three kinds of files of a world. */
	private static final String LAND = "chunk", CREATURES = "entities";
	/** Changes a block without anybody noticing: nothing falls, drops, spreads or gets redstone. */
	private static final int QUIETLY = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
	/** New maps in here get numbers nobody at home will ever get to. */
	private static final int MAPS = 1_500_000_000;
	/** So many pieces that have changed at home are brought up to date per tick, and so many new ones are asked for. */
	private static final int AGAIN = 3, NEW = 2;
	/** Nothing moves in the copy before it begins: no furnace burns and no wheat grows there without the real one. */
	private static final TickRateManager STILL = new TickRateManager();
	static { STILL.setFrozen(true); }
	/** If the land is not let go by itself after so many ticks, it is taken away. */
	private static final int LONGEST_GOODBYE = 60 * 20;

	/** Put onto everything of Minecraft that has to be changed for this. Without one of them the copy could be empty, so then there is none. */
	public interface Works {}

	private enum State { /** Pieces are brought over, and kept as they are at home. */ GROWS, /** People are in it. From here on it goes its own way. */ LIVES, /** Everybody is home. */ GOES }

	/** There is never more than one. Also read by the threads that make land. */
	private static volatile Mirror now;

	final ServerLevel real, level;
	private final MinecraftServer server;
	private volatile State state = State.GROWS;
	/** Pieces that were written to the folder of the copy, by the kind of file: from then on they come from there. */
	private final Map<String, Set<Long>> kept = Map.of(LAND, ConcurrentHashMap.newKeySet(), CREATURES, ConcurrentHashMap.newKeySet(), "poi", ConcurrentHashMap.newKeySet());
	/** Pieces that came from the real world, and those in which something had to be different from the start. */
	private final Set<Long> copied = ConcurrentHashMap.newKeySet(), different = ConcurrentHashMap.newKeySet();
	/** Pieces whose real creatures were awake when they were brought over: they come over at the start, wherever they are by then. */
	private final LongSet owed = new LongOpenHashSet();
	/** Real creatures that have a copy. */
	private final Set<UUID> twins = ConcurrentHashMap.newKeySet();
	/** Pieces that changed at home since they were brought over; after the start those that changed at home and those that changed in here. */
	private final LongLinkedOpenHashSet stale = new LongLinkedOpenHashSet();
	private final LongSet changedAtHome = new LongOpenHashSet(), changed = new LongOpenHashSet();
	private final LongSet held = new LongOpenHashSet();
	private final LongLinkedOpenHashSet wanted = new LongLinkedOpenHashSet();
	private final Map<MapId, MapItemSavedData> maps = new HashMap<>();
	private int nextMap = MAPS, goodbye;
	private CompletableFuture<?> written;

	private Mirror(MinecraftServer server) {
		this.server = server;
		real = server.overworld();
		var data = server.getWorldData();
		ServerAccess a = (ServerAccess) server;
		// Chests and creatures roll their dice in here with dice of their own, or the real ones would give something else afterwards.
		level = new ServerLevel(server, a.season$arena$executor(), a.season$arena$storage(), new DerivedLevelData(data, data.overworldData()), KEY, new LevelStem(real.dimensionTypeRegistration(), real.getChunkSource().getGenerator()),
			real.isDebug(), BiomeManager.obfuscateSeed(data.worldGenOptions().seed()), List.of(), false, new RandomSequences());
		// Nothing is let go or written before it begins.
		level.noSave = true;
	}

	/** @throws IllegalStateException if the last one is still there; see {@link #busy} */
	static Mirror open(MinecraftServer server) {
		if (now != null) throw new IllegalStateException("The last copy of the world is still there");
		for (Class<?> c : new Class<?>[] { SimpleRegionStorage.class, ServerLevel.class, LevelChunk.class, ServerPlayer.class, ChunkMap.class }) if (!Works.class.isAssignableFrom(c)) throw new IllegalStateException("Another mod keeps this one from changing " + c.getSimpleName());
		Mirror m = new Mirror(server);
		m.wide();
		((ServerAccess) server).season$arena$levels().put(KEY, m.level);
		m.level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
		server.getPlayerList().addWorldborderListener(m.level);
		m.level.setSpawnSettings(m.level.isSpawningMonsters());
		now = m;
		ServerWorldEvents.LOAD.invoker().onWorldLoad(server, m.level);
		return m;
	}

	/** The border of the real world, which is where nobody ever gets. A small one would keep animals out of all land that is made while it stands. */
	void wide() {
		WorldBorder b = level.getWorldBorder(), is = real.getWorldBorder();
		b.setCenter(is.getCenterX(), is.getCenterZ());
		b.setSize(is.getSize());
		b.setDamagePerBlock(is.getDamagePerBlock());
		b.setSafeZone(is.getSafeZone());
		b.setWarningBlocks(is.getWarningBlocks());
		b.setWarningTime(is.getWarningTime());
	}

	/** The last one is not completely gone. */
	static boolean busy() { return now != null; }
	static Mirror now() { return now; }
	public static ResourceKey<Level> key() { return KEY; }
	public static boolean is(Level level) { return level.dimension() == KEY; }
	private static Mirror of(Level level) { Mirror m = now; return m != null && m.level == level ? m : null; }
	/** Our own blocks, which nothing at home can blow up. */
	public static boolean ours(BlockState s) { return s.getBlock().builtInRegistryHolder().key().identifier().getNamespace().equals(Season.ID); }
	/** What the players' games are told: to them it is the world they were in all the time. */
	public static ResourceKey<Level> seen(ResourceKey<Level> dimension) { return dimension == KEY ? Level.OVERWORLD : dimension; }

	// ---- growing

	/** Asks for the land around these places, the nearest first. Call it as often as people move. @param first places that need only little land, but that at once */
	void around(Collection<ChunkPos> first, int little, Collection<ChunkPos> places, int radius) {
		wanted.clear();
		ask(first, little);
		ask(places, radius);
	}
	private void ask(Collection<ChunkPos> places, int radius) {
		for (int r = 0; r <= radius; r++) for (ChunkPos c : places) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (Math.max(Math.abs(x), Math.abs(z)) == r) {
			long at = ChunkPos.asLong(c.x + x, c.z + z);
			if (!held.contains(at)) wanted.add(at);
		}
	}
	/** Pieces that were asked for and have not been begun. */
	int waiting() { return wanted.size(); }
	int size() { return held.size(); }

	/** Whether all land this close to the place is there. */
	boolean there(ChunkPos c, int radius) {
		for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) if (at(ChunkPos.asLong(c.x + x, c.z + z)) == null) return false;
		return true;
	}
	/** The piece if people can stand in it, or null. */
	private LevelChunk at(long at) {
		ChunkHolder h = level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(at);
		return h == null ? null : h.getTickingChunk();
	}

	/** Once per tick while it grows. @param hurry how many times as fast as usual */
	void grow(int hurry) {
		for (int i = 0; i < NEW * hurry && !wanted.isEmpty(); i++) {
			long at = wanted.removeFirstLong();
			// One around it, or people could not be sent this piece.
			if (held.add(at)) level.getChunkSource().addTicketWithRadius(Fields.TICKET, new ChunkPos(at), 1);
		}
		again(AGAIN * hurry);
	}
	/** Brings up to so many pieces that have changed at home up to date. Not while walking through the list itself, because a piece that is made anew may bring in its neighbours, and those are taken off it. */
	private void again(int most) {
		int n = 0;
		for (long at : stale.toLongArray()) {
			if (n >= most) return;
			if (!stale.remove(at) || foreign(at)) continue;
			if (refresh(at)) n++; else stale.add(at);
		}
	}

	/** Whether time stands still in this world, or null for every other one. */
	public static TickRateManager still(Level level) { Mirror m = of(level); return m != null && m.state == State.GROWS ? STILL : null; }

	/**
	 * Once a real block, a chest or the light in a real piece has changed. Called very often, by the server itself.
	 * The thread that makes light calls it as well, for every piece that is loaded: that is no change, and these lists belong to the server alone.
	 */
	public static void marked(LevelChunk c) {
		Mirror m = now;
		if (m == null || !m.server.isSameThread()) return;
		if (c.getLevel() == m.real) (m.state == State.GROWS ? m.stale : m.changedAtHome).add(c.getPos().toLong());
		else if (c.getLevel() == m.level && m.state == State.LIVES) m.changed.add(c.getPos().toLong());
	}
	/** Loading a piece also counts as a change to Minecraft. */
	static void loaded(ServerLevel level, LevelChunk c) {
		Mirror m = of(level);
		if (m != null && !m.kept.get(LAND).contains(c.getPos().toLong())) m.changed.remove(c.getPos().toLong());
	}

	/** Not brought over and not on its way: it comes as it is then when it is needed. */
	private boolean foreign(long at) { return !held.contains(at) && level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(at) == null; }

	/** Makes a piece that is there already the same as the real one again. False if it has to be tried again later: it is on its way, and the change may have come too late for it. */
	private boolean refresh(long at) {
		LevelChunk from = real.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at)), to = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
		if (to == null) return false;
		if (from == null) return true;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		LevelChunkSection[] a = from.getSections(), b = to.getSections();
		for (int i = 0; i < a.length; i++) {
			if (a[i].hasOnlyAir() && b[i].hasOnlyAir()) continue;
			int bottom = level.getSectionYFromSectionIndex(i) << 4;
			for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
				BlockState is = a[i].getBlockState(x, y, z);
				if (is != b[i].getBlockState(x, y, z)) put(to, p.set(from.getPos().getBlockX(x), bottom + y, from.getPos().getBlockZ(z)), is);
			}
		}
		for (BlockPos pos : List.copyOf(from.getBlockEntitiesPos())) {
			CompoundTag is = saved(from, pos), was = saved(to, pos);
			if (is == null) continue;
			if (Twin.block(is)) different.add(at);
			if (is.equals(was)) continue;
			// A new one and not the old one with new contents: the chests of some mods only add to what they hold.
			BlockEntity be = BlockEntity.loadStatic(pos, to.getBlockState(pos), is, server.registryAccess());
			if (be == null) continue;
			to.removeBlockEntity(pos);
			to.addAndRegisterBlockEntity(be);
			if (state == State.LIVES) level.getChunkSource().blockChanged(pos);
		}
		return true;
	}
	/** Not through the world itself: Lithium asks all neighbours there, and one that is still being made would hold up the whole server for seconds. */
	private void put(LevelChunk to, BlockPos pos, BlockState is) {
		BlockState was = to.setBlockState(pos, is, QUIETLY);
		if (was == null) return;
		level.updatePOIOnBlockStateChange(pos, was, is);
		if (state == State.LIVES) level.getChunkSource().blockChanged(pos);
	}
	private CompoundTag saved(LevelChunk c, BlockPos pos) {
		CompoundTag tag = c.getBlockEntityNbtForSaving(pos, server.registryAccess());
		if (tag != null) tag.remove("keepPacked");
		return tag;
	}

	// ---- where land comes from

	/**
	 * Minecraft wants to read a piece of the copy. Called from any thread.
	 * @return null if it was changed in this match and has to come from the copy's own files
	 */
	public static CompletableFuture<Optional<CompoundTag>> read(SimpleRegionStorage from, ChunkPos pos) {
		Mirror m = now;
		if (m == null || m.state == State.GOES) return CompletableFuture.completedFuture(Optional.empty());
		String kind = from.storageInfo().type();
		if (m.kept.get(kind) != null && m.kept.get(kind).contains(pos.toLong())) return null;
		return switch (kind) {
			case LAND -> m.onServer(() -> m.land(pos));
			case CREATURES -> m.onServer(() -> m.creatures(pos));
			// Beds and workplaces: Minecraft finds them again by looking at the blocks.
			default -> CompletableFuture.completedFuture(Optional.empty());
		};
	}
	/** Minecraft wants to write a piece of the copy. False if nobody needs it any more. */
	public static boolean writes(SimpleRegionStorage to, ChunkPos pos) {
		Mirror m = now;
		if (m == null || m.state != State.LIVES) return false;
		Set<Long> k = m.kept.get(to.storageInfo().type());
		if (k != null) k.add(pos.toLong());
		return true;
	}
	/** Nothing of it is worth keeping once everybody is home. */
	public static boolean forgets(Level level) { Mirror m = now; return is(level) && (m == null || m.level != level || m.state == State.GOES); }

	private <T> CompletableFuture<T> onServer(Supplier<CompletableFuture<T>> what) {
		if (server.isSameThread()) return what.get();
		// Not the server's own list of tasks: that one is not looked at while the server waits for a piece of land.
		return CompletableFuture.supplyAsync(what, ((ChunkMapAccess) level.getChunkSource().chunkMap).season$arena$tasks()).thenCompose(f -> f);
	}

	private CompletableFuture<Optional<CompoundTag>> land(ChunkPos pos) {
		ChunkMap map = real.getChunkSource().chunkMap;
		ChunkHolder h = map.getUpdatingChunkIfPresent(pos.toLong());
		if (h == null) h = ((ChunkMapAccess) map).season$arena$leaving().get(pos.toLong());
		ChunkAccess c = h == null ? null : h.getLatestChunk();
		if (c instanceof ImposterProtoChunk i) c = i.getWrapped();
		// Land that is only half made may be worked on by another thread right now.
		if (c instanceof LevelChunk || c != null && h.isReadyForSaving() && c.getPersistedStatus() != ChunkStatus.EMPTY) {
			stale.remove(pos.toLong());
			late.remove(pos.toLong());
			SerializableChunkData is = SerializableChunkData.copyOf(real, c);
			return CompletableFuture.supplyAsync(() -> Optional.of(taken(pos, is.write())), Util.backgroundExecutor());
		}
		return file(map, "region", pos).thenApplyAsync(o -> o.map(t -> taken(pos, t.copy())), Util.backgroundExecutor());
	}
	private CompoundTag taken(ChunkPos pos, CompoundTag chunk) {
		if (Twin.chunk(chunk)) different.add(pos.toLong());
		copied.add(pos.toLong());
		return chunk;
	}

	private CompletableFuture<Optional<CompoundTag>> creatures(ChunkPos pos) {
		if (real.areEntitiesLoaded(pos.toLong())) {
			// They walk around until it begins, so they come over in that moment.
			if (state == State.GROWS) { owed.add(pos.toLong()); return CompletableFuture.completedFuture(Optional.empty()); }
			ListTag all = new ListTag();
			AABB box = new AABB(pos.getMinBlockX(), Integer.MIN_VALUE, pos.getMinBlockZ(), pos.getMaxBlockX() + 1, Integer.MAX_VALUE, pos.getMaxBlockZ() + 1);
			for (Entity e : real.getEntities((Entity) null, box, e -> e.chunkPosition().equals(pos))) { CompoundTag twin = twin(e); if (twin != null) all.add(twin); }
			return CompletableFuture.completedFuture(all.isEmpty() ? Optional.empty() : Optional.of(together(pos, all)));
		}
		SimpleRegionStorage files = ((EntityStorageAccess) ((EntitiesAccess) ((LevelAccess) real).season$arena$entities()).season$arena$files()).season$arena$region();
		return file(files, "entities", pos).thenApplyAsync(o -> o.map(t -> {
			CompoundTag is = files.upgradeChunkTag(t.copy(), -1);
			is.put("Entities", Twin.creatures(is.getListOrEmpty("Entities"), twins::add));
			return is;
		}), Util.backgroundExecutor());
	}
	private static CompoundTag together(ChunkPos pos, ListTag all) {
		CompoundTag tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
		tag.put("Entities", all);
		tag.store("Position", ChunkPos.CODEC, pos);
		return tag;
	}
	private CompoundTag twin(Entity e) {
		// Players, and whoever sits on something: that one brings them along.
		if (e instanceof net.minecraft.world.entity.player.Player || e.isRemoved() || e.isPassenger()) return null;
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(e.problemPath(), Season.LOG)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, server.registryAccess());
			return e.save(out) ? Twin.creature(out.buildResult(), twins::add) : null;
		}
	}

	/** Reads a piece from the real files. Minecraft makes a new, empty file whenever it looks for one that is not there, and that would be a change to the real world. */
	private CompletableFuture<Optional<CompoundTag>> file(SimpleRegionStorage from, String folder, ChunkPos pos) {
		Path file = DimensionType.getStorageFolder(Level.OVERWORLD, server.getWorldPath(LevelResource.ROOT)).resolve(folder).resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
		if (Files.exists(file)) return from.read(pos);
		// Something may be on its way to the disk.
		return from.synchronize(false).thenCompose(v -> Files.exists(file) ? from.read(pos) : CompletableFuture.completedFuture(Optional.empty()));
	}

	// ---- living

	/** From this moment on it goes its own way. Everything that has changed at home since it was brought over is brought up to date, and all creatures come over. */
	void begin() {
		long t = System.nanoTime();
		int pieces = stale.size();
		again(Integer.MAX_VALUE);
		long blocks = System.nanoTime();
		List<LevelChunk> all = new ArrayList<>();
		for (long at : ((ChunkMapAccess) level.getChunkSource().chunkMap).season$arena$all().keySet().toLongArray()) { LevelChunk c = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at)); if (c != null) all.add(c); }
		for (LevelChunk c : all) plans(c);
		int n = creatures(all);
		// They have fallen asleep in the meantime.
		for (long at : owed) if (!real.areEntitiesLoaded(at)) asleep(new ChunkPos(at));
		owed.clear();
		level.setRainLevel(real.getRainLevel(1));
		level.setThunderLevel(real.getThunderLevel(1));
		changed.clear();
		// What has not come yet: it may have been read before the last change at home.
		late = new LongOpenHashSet(stale);
		stale.clear();
		state = State.LIVES;
		level.noSave = false;
		Season.LOG.info("The copy of the world begins with {} pieces of land and {} creatures: {} ms for {} pieces that had changed, {} ms for the rest", all.size(), n, (blocks - t) / 1_000_000, pieces, (System.nanoTime() - blocks) / 1_000_000);
	}
	/** Pieces that were on their way when it began and have to be looked at once more. */
	private LongSet late = new LongOpenHashSet();

	/** Water that is about to flow, a repeater that is about to click: the same as at home, at the same moment. */
	private void plans(LevelChunk to) {
		LevelChunk from = real.getChunkSource().getChunkNow(to.getPos().x, to.getPos().z);
		if (from == null || from.getFullStatus() == null || !from.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)) return;
		if (from.getBlockTicks().count() + to.getBlockTicks().count() + from.getFluidTicks().count() + to.getFluidTicks().count() == 0) return;
		ChunkPos c = to.getPos();
		BoundingBox box = new BoundingBox(c.getMinBlockX(), level.getMinY(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxY(), c.getMaxBlockZ());
		level.getBlockTicks().clearArea(box);
		level.getBlockTicks().copyAreaFrom(real.getBlockTicks(), box, Vec3i.ZERO);
		level.getFluidTicks().clearArea(box);
		level.getFluidTicks().copyAreaFrom(real.getFluidTicks(), box, Vec3i.ZERO);
	}

	private int creatures(List<LevelChunk> all) {
		LongSet here = new LongOpenHashSet();
		for (LevelChunk c : all) if (real.areEntitiesLoaded(c.getPos().toLong())) here.add(c.getPos().toLong());
		for (long at : owed) if (real.areEntitiesLoaded(at)) here.add(at);
		// Somebody has come there since they were read from the disk.
		List<Entity> old = new ArrayList<>();
		for (Entity e : level.getAllEntities()) if (here.contains(e.chunkPosition().toLong())) old.add(e);
		if (!old.isEmpty()) { old.forEach(Entity::discard); twins.clear(); for (Entity e : level.getAllEntities()) if (!e.isRemoved()) twins.add(Twin.of(e.getUUID())); }
		int n = 0;
		List<Entity> real = new ArrayList<>();
		for (Entity e : this.real.getAllEntities()) if (here.contains(e.chunkPosition().toLong())) real.add(e);
		for (Entity e : real) {
			try {
				CompoundTag twin = twin(e);
				if (twin == null) continue;
				// Whatever somebody can see comes at once, the rest in the next moments: hundreds in one tick are a hitch.
				if (this.real.players().stream().anyMatch(p -> p.distanceToSqr(e) < SEEN * SEEN)) wake(twin); else coming.add(twin);
				n++;
			} catch (RuntimeException wrong) { Season.LOG.warn("{} cannot come along into the copy of the world", e, wrong); }
		}
		return n;
	}
	/** Creatures far away from everybody, as they were at the start. */
	private final ArrayDeque<CompoundTag> coming = new ArrayDeque<>();
	private static final int SEEN = 80, COME = 25;
	private void wake(CompoundTag twin) {
		try {
			Entity copy = EntityType.loadEntityRecursive(twin, level, EntitySpawnReason.LOAD, x -> x);
			if (copy != null) level.tryAddFreshEntityWithPassengers(copy);
		} catch (RuntimeException e) { Season.LOG.warn("{} cannot come along into the copy of the world", twin.getStringOr("id", "Something"), e); }
	}
	private void asleep(ChunkPos pos) {
		creatures(pos).thenAcceptAsync(o -> o.ifPresent(t -> { if (state == State.LIVES) for (Tag c : t.getListOrEmpty("Entities")) if (c instanceof CompoundTag twin) wake(twin); }), server)
			.exceptionally(e -> { Season.LOG.warn("The creatures at {} cannot come along into the copy of the world", pos, e); return null; });
	}

	/** Once per tick while people are in it. */
	void live() {
		for (int i = 0; i < COME && !coming.isEmpty(); i++) wake(coming.poll());
		if (late.isEmpty()) return;
		for (long at : late.toLongArray()) {
			LevelChunk to = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
			if (to == null) { if (foreign(at)) late.remove(at); continue; }
			if (!late.remove(at)) continue;
			refresh(at);
			changed.remove(at);
		}
	}

	/** People have land of their own around them by now. Only these places stay. */
	void letGo(Collection<ChunkPos> stay) {
		LongSet keep = new LongOpenHashSet();
		for (ChunkPos c : stay) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) keep.add(ChunkPos.asLong(c.x + x, c.z + z));
		held.removeIf(at -> {
			if (keep.contains(at)) return false;
			level.getChunkSource().removeTicketWithRadius(Fields.TICKET, new ChunkPos(at), 1);
			return true;
		});
		wanted.clear();
	}

	/** Whether somebody who has seen this piece at one side knows what it looks like at the other. That it was written to the disk says nothing: Minecraft also writes what was only loaded. */
	static boolean same(long at) {
		Mirror m = now;
		return m != null && m.copied.contains(at) && !m.different.contains(at) && !m.changed.contains(at) && !m.changedAtHome.contains(at);
	}

	/** Has not been brought over yet, so nobody knows whether it will look the same. */
	static boolean unseen(long at) { Mirror m = now; return m != null && !m.copied.contains(at) && !m.kept.get(LAND).contains(at); }

	// ---- maps

	/** A map in somebody's hand goes on being drawn in here, but only the copy of it. Null for every other world. */
	public static MapItemSavedData map(ServerLevel level, MapId id) {
		Mirror m = of(level);
		if (m == null || level != m.level) return null;
		MapItemSavedData mine = m.maps.get(id);
		if (mine != null || id.id() >= MAPS) return mine;
		MapItemSavedData is = m.real.getMapData(id);
		if (is == null) return null;
		var ops = m.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		if (!(MapItemSavedData.CODEC.encodeStart(ops, is).result().orElse(null) instanceof CompoundTag tag)) return null;
		if (is.dimension == Level.OVERWORLD) tag.putString("dimension", KEY.identifier().toString());
		mine = MapItemSavedData.CODEC.parse(ops, tag).result().orElse(null);
		if (mine != null) m.maps.put(id, mine);
		return mine;
	}
	public static void map(ServerLevel level, MapId id, MapItemSavedData data) { Mirror m = of(level); if (m != null) m.maps.put(id, data); }
	public static MapId newMap(ServerLevel level) { Mirror m = of(level); return m == null ? new MapId(MAPS) : new MapId(m.nextMap++); }

	// ---- going

	/** Everybody is home. It is gone some ticks later. */
	void close() {
		if (state == State.GOES) return;
		state = State.GOES;
		letGo(List.of());
		level.noSave = false;
	}

	/** Once per tick. */
	static void tick(MinecraftServer server) {
		Mirror m = now;
		if (m == null || m.server != server) return;
		if (m.state == State.LIVES) m.live();
		if (m.state != State.GOES) return;
		boolean longest = ++m.goodbye > LONGEST_GOODBYE;
		if (m.written == null && (longest || m.level.players().isEmpty() && !m.level.getChunkSource().chunkMap.hasWork())) m.written = m.write();
		if (m.written != null && (longest || m.written.isDone())) m.end();
	}
	/** Minecraft waits for the disk when it closes a world. That can take half a second, so it is waited for here first while everybody plays on. */
	private CompletableFuture<?> write() {
		SimpleRegionStorage creatures = ((EntityStorageAccess) ((EntitiesAccess) ((LevelAccess) level).season$arena$entities()).season$arena$files()).season$arena$region();
		return CompletableFuture.allOf(level.getChunkSource().chunkMap.synchronize(true), creatures.synchronize(true));
	}
	/** The server has closed, and its worlds with it. */
	static void forget() { now = null; }
	private void end() {
		// Nobody belongs in here any more, but somebody may have come in with a command.
		for (ServerPlayer p : List.copyOf(level.players())) if (Arena.bringHome(p) && p.level() == level) p.teleport(new TeleportTransition(real, p.position(), Vec3.ZERO, p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
		((ServerAccess) server).season$arena$levels().remove(KEY);
		ServerWorldEvents.UNLOAD.invoker().onWorldUnload(server, level);
		try { level.close(); } catch (IOException | RuntimeException e) { Season.LOG.error("The copy of the world could not be closed", e); }
		now = null;
	}
}
