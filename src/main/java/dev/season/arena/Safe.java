package dev.season.arena;

import dev.season.Season;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The files behind the {@link Vault}: {@code season_arena/<player>.nbt} in the world folder, each written twice. What was given back goes to {@code season_arena/done} for some time,
 * so that a person can still look into it if something went wrong.
 */
final class Safe implements Vault.Disk<CompoundTag> {
	/** Enough to look back at an evening, small enough to never matter on the disk (some kilobytes each). */
	private static final int OLD_ONES = 10;
	private final Path dir;
	private final MinecraftServer server;

	Safe(MinecraftServer server) { this(server, server.getWorldPath(LevelResource.ROOT).resolve("season_arena")); }
	Safe(MinecraftServer server, Path dir) { this.server = server; this.dir = dir; }

	private Path file(UUID who) { return dir.resolve(who + ".nbt"); }
	private Path copy(UUID who) { return dir.resolve(who + ".copy.nbt"); }

	@Override public void write(UUID who, Vault.Kept<CompoundTag> kept) throws IOException {
		CompoundTag tag = new CompoundTag();
		tag.putLong("number", kept.number());
		tag.put("all", kept.all());
		Files.createDirectories(dir);
		byte[] data = pack(tag);
		// The copy first: as long as the file itself is not there, nothing counts as kept.
		put(copy(who), data);
		put(file(who), data);
	}

	@Override public Vault.Kept<CompoundTag> read(UUID who) throws IOException {
		CompoundTag tag;
		try { tag = unpack(Files.readAllBytes(file(who))); }
		catch (NoSuchFileException e) { return null; }
		catch (IOException | RuntimeException e) {
			Season.LOG.error("The kept things of {} cannot be read, taking the copy", who, e);
			try { tag = unpack(Files.readAllBytes(copy(who))); } catch (RuntimeException f) { throw new IOException(f); }
		}
		CompoundTag all = tag.getCompound("all").orElseThrow(() -> new IOException("Nothing in the kept file of " + who));
		int version = NbtUtils.getDataVersion(all), now = NbtUtils.getDataVersion(NbtUtils.addCurrentDataVersion(new CompoundTag()));
		// The world may have been opened with a newer Minecraft in the meantime.
		if (version != now) all = DataFixTypes.PLAYER.updateToCurrentVersion(server.getFixerUpper(), all, version);
		return new Vault.Kept<>(tag.getLongOr("number", 0), all);
	}

	@Override public void done(UUID who, long number) throws IOException {
		Files.deleteIfExists(copy(who));
		if (!Files.exists(file(who))) return;
		Path old = dir.resolve("done");
		Files.createDirectories(old);
		move(file(who), old.resolve(who + "." + System.currentTimeMillis() + ".nbt"));
		try (Stream<Path> all = Files.list(old)) {
			List<Path> mine = all.filter(p -> p.getFileName().toString().startsWith(who + ".")).sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
			for (Path p : mine.subList(Math.min(OLD_ONES, mine.size()), mine.size())) Files.deleteIfExists(p);
		} catch (IOException e) { Season.LOG.warn("Could not tidy up {}", old, e); }
	}

	@Override public Collection<UUID> all() throws IOException {
		Set<UUID> all = new HashSet<>();
		if (Files.isDirectory(dir)) try (Stream<Path> files = Files.list(dir)) {
			for (Path p : files.toList()) {
				String name = p.getFileName().toString();
				if (name.length() == 40 && name.endsWith(".nbt")) try { all.add(UUID.fromString(name.substring(0, 36))); } catch (IllegalArgumentException e) { /* not one of ours */ }
			}
		}
		return all;
	}

	static byte[] pack(CompoundTag tag) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		NbtIo.writeCompressed(tag, out);
		return out.toByteArray();
	}
	static CompoundTag unpack(byte[] data) throws IOException { return NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap()); }

	/** Replaces a file in one step: whoever reads it finds either the old or the new one, complete, even after a power cut. */
	static void put(Path to, byte[] data) throws IOException {
		Path tmp = to.resolveSibling(to.getFileName() + ".tmp");
		try (FileChannel c = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
			for (ByteBuffer b = ByteBuffer.wrap(data); b.hasRemaining(); ) c.write(b);
			c.force(true);
		}
		move(tmp, to);
	}

	/** Windows refuses while a virus scanner or a backup looks at the file, usually for some milliseconds only. */
	private static void move(Path from, Path to) throws IOException {
		for (int i = 0; ; i++) try { Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); return; }
		catch (IOException e) {
			if (i == 8) throw e;
			try { Thread.sleep(15); } catch (InterruptedException x) { Thread.currentThread().interrupt(); throw e; }
		}
	}
}
