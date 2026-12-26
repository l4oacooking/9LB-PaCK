package dev.season.api;

import dev.season.Season;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Keeps the money and everything else in a {@link Store} safe from a power cut or a broken file.
 * Files are replaced in one step (see the mixin), a copy of all of them is made at every start and every hour of play, and a file that cannot be read is taken from the newest copy that can.
 */
public final class Backups {
	private static final String FOLDER = "season_backup";
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final int KEPT = 12, HOUR = 72_000;
	/** Packed stages of the tour truck lie beside the data folder, one file each. */
	private static final String STAGES = "season_concerts";

	private Backups() {}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> copy(folder(server)));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % HOUR != 0 || server.getTickCount() == 0) return;
			Path data = folder(server);
			Util.ioPool().execute(() -> copy(data));
		});
	}

	static Path folder(MinecraftServer server) { return server.getWorldPath(LevelResource.ROOT).resolve("data").normalize(); }

	/** Whether this file is one of ours. */
	public static boolean ours(Path file) { return file.getFileName().toString().startsWith(Season.ID + "_"); }

	/** Writes next to the old file and then puts it in its place, so there is always one that is whole. */
	public static void write(CompoundTag tag, Path file) throws IOException {
		Path fresh = file.resolveSibling(file.getFileName() + ".new");
		NbtIo.writeCompressed(tag, fresh);
		try {
			Files.move(fresh, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			// Something else on the computer is reading the old file at this moment.
			NbtIo.writeCompressed(tag, file);
			Files.deleteIfExists(fresh);
		}
	}

	/** Copies all files of the mod into a folder with the time as its name. */
	static synchronized void copy(Path data) {
		if (!Files.isDirectory(data)) return;
		try (Stream<Path> all = Files.list(data)) {
			List<Path> files = all.filter(f -> ours(f) && f.getFileName().toString().endsWith(".dat")).toList();
			if (files.isEmpty()) return;
			Path to = Files.createDirectories(data.resolve(FOLDER).resolve(LocalDateTime.now().format(STAMP)));
			for (Path f : files) Files.copy(f, to.resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			stages(data.resolveSibling(STAGES), to.resolve(STAGES));
			List<Path> copies = copies(data);
			for (Path old : copies.subList(Math.min(KEPT, copies.size()), copies.size())) {
				// What is inside comes before the folder it lies in.
				try (Stream<Path> inside = Files.walk(old)) { for (Path f : inside.sorted(Comparator.reverseOrder()).toList()) Files.delete(f); }
			}
		} catch (IOException e) {
			Season.LOG.error("Could not make a copy of the saved data", e);
		}
	}

	private static void stages(Path from, Path to) throws IOException {
		if (!Files.isDirectory(from)) return;
		try (Stream<Path> all = Files.list(from)) {
			for (Path f : all.filter(f -> f.getFileName().toString().endsWith(".nbt")).toList()) {
				Files.createDirectories(to);
				// A stage that is unfolded at this moment takes its file with it.
				try { Files.copy(f, to.resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING); } catch (NoSuchFileException gone) { continue; }
			}
		}
	}

	/** Newest first. */
	private static List<Path> copies(Path data) throws IOException {
		Path in = data.resolve(FOLDER);
		if (!Files.isDirectory(in)) return List.of();
		try (Stream<Path> all = Files.list(in)) { return all.filter(f -> f.getFileName().toString().matches("\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d-\\d\\d")).sorted(Comparator.comparing((Path f) -> f.getFileName().toString()).reversed()).toList(); }
	}

	/** Called when Minecraft has nothing for this name. Null if there never was a file, or no copy of it can be read. */
	static <B extends SavedData> B rescue(MinecraftServer server, DimensionDataStorage storage, SavedDataType<B> type) {
		Path data = folder(server), file = data.resolve(type.id() + ".dat");
		if (!Files.exists(file)) return null;
		try {
			Path aside = Files.createDirectories(data.resolve(FOLDER).resolve("broken")).resolve(type.id() + "_" + LocalDateTime.now().format(STAMP) + ".dat");
			Files.copy(file, aside, StandardCopyOption.REPLACE_EXISTING);
			Season.LOG.error("{} cannot be read. It is kept as {}", file, aside);
			for (Path copy : copies(data)) {
				if (!Files.exists(copy.resolve(type.id() + ".dat"))) continue;
				try {
					CompoundTag tag = storage.readTagFromDisk(FOLDER + "/" + copy.getFileName() + "/" + type.id(), type.dataFixType(), SharedConstants.getCurrentVersion().dataVersion().version());
					B found = type.codec().parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("data")).result().orElse(null);
					if (found == null) continue;
					Season.LOG.error("{} comes from the copy of {}", type.id(), copy.getFileName());
					return found;
				} catch (Exception e) {
					Season.LOG.error("The copy of {} cannot be read either", copy.getFileName());
				}
			}
		} catch (IOException e) {
			Season.LOG.error("Could not look for copies of {}", type.id(), e);
		}
		Season.LOG.error("There is no copy of {} that can be read, it starts empty", type.id());
		return null;
	}
}
