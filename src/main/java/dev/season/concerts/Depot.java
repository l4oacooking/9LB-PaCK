package dev.season.concerts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Keeps packed stages on disk, one file each in {@code <world>/season_concerts}. The files are the only truth; the item is just a key to one.
 *
 * <p>The world is saved now and then, a file at once. So after a crash the world can be older than the file, and a stage would be there twice or not at all.
 * Therefore every job is written down first (a {@link Journal}), and each chunk it changes gets a mark that is saved in the same moment as its blocks.
 * After a crash the marks say for every chunk exactly whether its blocks are in the world or in the truck.
 */
public final class Depot {
	/**
	 * A job whose result may not be in the saved world yet.
	 * @param mark what is written on the chunks @param out true = being unfolded there, false = being packed there
	 */
	public record Journal(UUID mark, boolean out, ResourceKey<Level> level, int x, int y, int z, int turns) {
		static final Codec<Journal> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("mark").forGetter(Journal::mark), Codec.BOOL.fieldOf("out").forGetter(Journal::out),
			ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(Journal::level), Codec.INT.fieldOf("x").forGetter(Journal::x), Codec.INT.fieldOf("y").forGetter(Journal::y),
			Codec.INT.fieldOf("z").forGetter(Journal::z), Codec.INT.fieldOf("turns").forGetter(Journal::turns)).apply(i, Journal::new));
	}

	/**
	 * A packed stage.
	 * @param owner whoever carried it last; they can put it into another truck if the item is lost @param at the clock when it was packed
	 * @param issue goes up when it is put into another truck, which makes the old item empty
	 */
	public record Load(UUID id, UUID owner, String name, int w, int h, int d, int blocks, long at, int issue, Optional<Journal> journal) {
		static final Codec<Load> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Load::id), UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Load::owner),
			Codec.STRING.fieldOf("name").forGetter(Load::name), Codec.INT.fieldOf("w").forGetter(Load::w), Codec.INT.fieldOf("h").forGetter(Load::h), Codec.INT.fieldOf("d").forGetter(Load::d),
			Codec.INT.optionalFieldOf("blocks", 0).forGetter(Load::blocks), Codec.LONG.optionalFieldOf("at", 0L).forGetter(Load::at), Codec.INT.optionalFieldOf("issue", 1).forGetter(Load::issue),
			Journal.CODEC.optionalFieldOf("journal").forGetter(Load::journal)).apply(i, Load::new));

		public boolean leaving() { return journal.isPresent() && journal.get().out; }
		Load journal(Journal j) { return new Load(id, owner, name, w, h, d, blocks, at, issue, Optional.ofNullable(j)); }
		Load owner(UUID who) { return new Load(id, who, name, w, h, d, blocks, at, issue, journal); }
		Load again() { return new Load(id, owner, name, w, h, d, blocks, at, issue + 1, journal); }
		public Area area() { return area(journal.orElseThrow()); }
		Load blocks(int n) { return new Load(id, owner, name, w, h, d, n, at, issue, journal); }
		Area area(Journal j) { return Area.placed(j.x, j.y, j.z, w, h, d, j.turns); }
	}

	/** Jobs that changed this chunk and are not finished yet. Saved together with its blocks. */
	private static final AttachmentType<List<String>> MARKS = AttachmentRegistry.createPersistent(Season.id("concerts_marks"), Codec.STRING.listOf());
	/** So long after a save its files have reached the disk for sure. */
	private static final int SURE = 200;
	/** Unfolded loads are kept this many times over, in case somebody needs one back. */
	private static final int KEPT = 30;

	private static final Map<UUID, Load> LOADS = new LinkedHashMap<>();
	private static final Map<UUID, Integer> SAVED = new HashMap<>();
	private static final Set<UUID> SETTLING = new HashSet<>();
	/** Could not be sorted out after a crash, so nobody knows where its blocks are. Stays closed until the next start tries again; a save proves nothing about it. */
	private static final Set<UUID> CLOSED = new HashSet<>();
	private static Path folder;
	/** The load that was read last, because its menu asks again and again. */
	private static UUID lastRead;
	private static CompoundTag last;

	private Depot() {}

	static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(Depot::open);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { LOADS.clear(); SAVED.clear(); SETTLING.clear(); CLOSED.clear(); folder = null; lastRead = null; last = null; });
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> saved(server, flush));
		ServerTickEvents.END_SERVER_TICK.register(Depot::tick);
	}

	private static void open(MinecraftServer server) {
		LOADS.clear(); SAVED.clear(); SETTLING.clear(); CLOSED.clear(); lastRead = null; last = null;
		folder = server.getWorldPath(LevelResource.ROOT).resolve("season_concerts");
		if (!Files.isDirectory(folder)) return;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.nbt")) {
			for (Path f : files) open(f);
		} catch (IOException e) { Season.LOG.error("The packed stages cannot be read", e); }
	}

	private static void open(Path f) {
		try {
			Load load = read(f).read("load", Load.CODEC).orElseThrow(() -> new IOException("no head"));
			LOADS.put(load.id, load);
			if (load.journal.isPresent()) SETTLING.add(load.id);
		} catch (IOException | RuntimeException e) { Season.LOG.error("A packed stage cannot be read and is left alone: {}", f, e); }
	}

	/** Forgets one load and reads it from the disk again, like after a crash. For the tests. */
	public static void reopen(UUID id) { lastRead = null; LOADS.remove(id); SAVED.remove(id); SETTLING.remove(id); CLOSED.remove(id); if (Files.exists(file(id))) open(file(id)); }

	// ---- files ----

	private static Path file(UUID id) { return folder.resolve(id + ".nbt"); }
	private static CompoundTag read(Path f) throws IOException { return NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()); }

	/** On disk for sure when this returns, or an exception and the old file is still there. */
	static void write(Load load, CompoundTag freight) throws IOException {
		CompoundTag all = new CompoundTag();
		all.store("load", Load.CODEC, load);
		all.put("freight", freight);
		Files.createDirectories(folder);
		Path to = file(load.id), tmp = folder.resolve(load.id + ".tmp");
		NbtIo.writeCompressed(all, tmp);
		try (FileChannel c = FileChannel.open(tmp, StandardOpenOption.WRITE)) { c.force(true); }
		if (!read(tmp).equals(all)) throw new IOException("what was written is not what was read back");
		Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		LOADS.put(load.id, load);
		lastRead = null;
	}

	/** What is in it. Only to be read. */
	static CompoundTag freight(UUID id) throws IOException {
		if (!id.equals(lastRead)) { last = read(file(id)).getCompoundOrEmpty("freight"); lastRead = id; }
		return last;
	}

	/** The load is in the world again. Its file is put aside, not deleted. False if the disk says no: then nothing has changed, and the marks on the chunks have to stay, or the next start would find it in the truck, too. */
	public static boolean archive(UUID id) {
		Path old = folder.resolve("unfolded");
		try {
			Files.createDirectories(old);
			Files.move(file(id), old.resolve(id + ".nbt"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) { Season.LOG.error("Could not put the unfolded stage {} aside", id, e); return false; }
		if (id.equals(lastRead)) { lastRead = null; last = null; }
		LOADS.remove(id); SAVED.remove(id); SETTLING.remove(id);
		try {
			List<Path> all = new ArrayList<>();
			try (DirectoryStream<Path> files = Files.newDirectoryStream(old, "*.nbt")) { files.forEach(all::add); }
			all.sort(Comparator.comparingLong(p -> p.toFile().lastModified()));
			for (int i = 0; i < all.size() - KEPT; i++) Files.deleteIfExists(all.get(i));
		} catch (IOException e) { Season.LOG.warn("Could not tidy up old unfolded stages", e); }
		return true;
	}
	/** Nobody can say any more where its blocks are, until the next start looks at the marks. */
	static void close(UUID id) { CLOSED.add(id); }

	// ---- asking ----

	/** The load with this id, or null. It may be busy: see {@link #busy}. */
	public static Load get(UUID id) { return LOADS.get(id); }
	/** Whether a stage was put down here a moment ago and is not saved for sure. Packed again right now, a crash could give its pictures and frames back twice. */
	static boolean fresh(ServerLevel level, Area a) {
		for (Load l : LOADS.values()) if (l.leaving() && l.journal.get().level == level.dimension() && l.area().meets(a)) return true;
		return false;
	}
	/** Not to be touched for a moment, until it is certain that the saved world agrees. */
	public static boolean busy(Load load) { return load.journal.isPresent(); }
	/** What somebody has packed, newest first. */
	public static List<Load> of(UUID owner) { return LOADS.values().stream().filter(l -> l.owner.equals(owner) && !l.leaving()).sorted(Comparator.comparingLong(Load::at).reversed()).toList(); }

	/** Changes the head of a file. False if the disk says no. */
	public static boolean change(Load load) {
		try { write(load, freight(load.id)); return true; } catch (IOException e) { Season.LOG.error("Could not write down the packed stage {}", load.id, e); return false; }
	}

	// ---- marks on chunks ----

	private static void chunks(Area a, java.util.function.BiConsumer<Integer, Integer> what) {
		for (int x = a.x0() >> 4; x <= a.x1() >> 4; x++) for (int z = a.z0() >> 4; z <= a.z1() >> 4; z++) what.accept(x, z);
	}
	private static List<String> marks(LevelChunk c) { return ((AttachmentTarget) c).getAttachedOrElse(MARKS, List.of()); }

	/** In the same tick as the blocks are changed, so both are saved together. */
	static void mark(ServerLevel level, Area area, UUID mark) {
		chunks(area, (x, z) -> { LevelChunk c = level.getChunk(x, z); List<String> all = new ArrayList<>(marks(c)); all.add(mark.toString()); ((AttachmentTarget) c).setAttached(MARKS, List.copyOf(all)); });
	}
	public static void unmark(ServerLevel level, Area area, UUID mark) {
		chunks(area, (x, z) -> {
			LevelChunk c = level.getChunk(x, z);
			List<String> rest = marks(c).stream().filter(m -> !m.equals(mark.toString())).toList();
			((AttachmentTarget) c).setAttached(MARKS, rest.isEmpty() ? null : rest);
		});
	}

	// ---- when the saved world agrees ----

	/** Whether it only waits for the world to be saved. */
	private static boolean waits(Load load) { return load.journal.isPresent() && !SETTLING.contains(load.id) && !CLOSED.contains(load.id) && !SAVED.containsKey(load.id); }

	private static void saved(MinecraftServer server, boolean flush) {
		if (folder == null) return;
		for (Load load : List.copyOf(LOADS.values())) {
			if (!waits(load)) continue;
			ServerLevel level = server.getLevel(load.journal.get().level);
			boolean[] all = {level != null};
			if (level != null) chunks(load.area(load.journal.get()), (x, z) -> { LevelChunk c = level.getChunkSource().getChunkNow(x, z); if (c != null && c.isUnsaved()) all[0] = false; });
			if (all[0]) SAVED.put(load.id, server.getTickCount() - (flush ? SURE : 0));
		}
	}

	private static void tick(MinecraftServer server) {
		if (folder == null) return;
		if (!SETTLING.isEmpty()) for (UUID id : List.copyOf(SETTLING)) settle(server, id);
		// Minecraft leaves out chunks whose neighbours are still loading. Without another try the truck would be closed until the next autosave, for up to five minutes.
		if (server.getTickCount() % SURE == 0 && LOADS.values().stream().anyMatch(Depot::waits)) server.saveEverything(true, false, false);
		if (SAVED.isEmpty() || server.getTickCount() % 10 != 0) return;
		for (Map.Entry<UUID, Integer> e : List.copyOf(SAVED.entrySet())) if (server.getTickCount() - e.getValue() >= SURE) confirm(server, e.getKey());
	}

	/** The job is in the saved world: from now on nothing can go back. */
	public static void confirm(MinecraftServer server, UUID id) {
		Load load = LOADS.get(id);
		SAVED.remove(id);
		if (load == null || load.journal.isEmpty()) return;
		Journal j = load.journal.get();
		// Once more in a while if the disk does not answer.
		if (j.out ? !archive(id) : !change(load.journal(null))) { SAVED.put(id, server.getTickCount()); return; }
		ServerLevel level = server.getLevel(j.level);
		if (level != null) unmark(level, load.area(j), j.mark);
	}

	/** After a crash: finds out for every chunk whether the blocks are in the world or in the truck. Waits until the pictures and frames there are loaded, too. */
	private static void settle(MinecraftServer server, UUID id) {
		Load load = LOADS.get(id);
		if (load == null || load.journal.isEmpty()) { SETTLING.remove(id); return; }
		Journal j = load.journal.get();
		ServerLevel level = server.getLevel(j.level);
		if (level == null) { SETTLING.remove(id); CLOSED.add(id); Season.LOG.warn("The packed stage {} belongs to a dimension that is gone: {}", load.name, j.level.identifier()); return; }
		Area area = load.area(j);
		boolean[] ready = {true};
		chunks(area, (x, z) -> {
			level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, new ChunkPos(x, z), 1);
			level.getChunk(x, z);
			if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) ready[0] = false;
		});
		if (!ready[0]) return;
		SETTLING.remove(id);
		try {
			Freight all = Freight.read(freight(id), server.registryAccess().lookupOrThrow(Registries.BLOCK));
			String mark = j.mark.toString();
			Predicate<int[]> marked = p -> marks(level.getChunk(p[0] >> 4, p[1] >> 4)).contains(mark);
			// A mark on a packed chunk: its blocks are gone from the world. A mark on an unfolded one: they are there.
			Freight left = all.only(p -> marked.test(place(load, j, p.x(), p.z())) != j.out,
				// Pictures and frames are saved in files of their own, so only looking helps.
				e -> level.getEntity(e.id()) == null);
			Season.LOG.info("Settled the packed stage \"{}\" after a crash: {} of {} blocks are in the truck, the others in the world", load.name, left.pieces().size(), all.pieces().size());
			if (left.isEmpty()) { if (!archive(id)) { CLOSED.add(id); return; } } else write(load.journal(null).blocks(left.pieces().size()), left.write());
			unmark(level, area, j.mark);
		} catch (IOException | Freight.Unreadable | RuntimeException e) { CLOSED.add(id); Season.LOG.error("The packed stage {} could not be settled and stays closed", load.name, e); }
	}

	private static int[] place(Load load, Journal j, int x, int z) {
		int cx = Math.clamp(x, 0, load.w - 1), cz = Math.clamp(z, 0, load.d - 1);
		return new int[] {j.x + Area.turnX(cx, cz, load.w, load.d, j.turns), j.z + Area.turnZ(cx, cz, load.w, load.d, j.turns)};
	}
}
