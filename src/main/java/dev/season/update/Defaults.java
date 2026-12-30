package dev.season.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Settings the pack starts with, from {@code defaults} in our own file. The packs bring some as well, but Lunar takes none from them, and whoever has the pack already gets no new ones that way:
 * Emotecraft's wheel would open on B, where secret missions are.
 * It runs before every other mod, or they would have written their own ones first. What a player has already stays as it is, so it can run at every start.
 */
public final class Defaults implements PreLaunchEntrypoint {
	private static final String OPTIONS = "options.txt";

	@Override public void onPreLaunch() {
		FabricLoader loader = FabricLoader.getInstance();
		if (loader.getEnvironmentType() != EnvType.CLIENT) return;
		loader.getModContainer("season").flatMap(m -> m.findPath("defaults")).ifPresent(from -> {
			// Not Season.LOG: that class would bring parts of Minecraft along, too early for the other mods.
			try { put(from, loader.getGameDir()); } catch (IOException | RuntimeException e) { LoggerFactory.getLogger("season").warn("Settings to start with were not written", e); }
		});
	}

	static void put(Path from, Path game) throws IOException {
		List<Path> files;
		try (Stream<Path> all = Files.walk(from)) { files = all.filter(Files::isRegularFile).toList(); }
		for (Path f : files) {
			String name = from.relativize(f).toString();
			Path to = game.resolve(name);
			if (name.equals(OPTIONS) && Files.exists(to)) add(Files.readAllLines(f), to);
			else if (!Files.exists(to)) {
				Files.createDirectories(to.getParent());
				Files.write(to, Files.readAllBytes(f));
			}
		}
	}

	/** Only lines about something the player's own file does not know yet. */
	private static void add(List<String> lines, Path options) throws IOException {
		List<String> own = Files.readAllLines(options, StandardCharsets.UTF_8), all = new ArrayList<>(own);
		Set<String> known = new HashSet<>();
		for (String s : own) known.add(key(s));
		for (String s : lines) if (known.add(key(s))) all.add(s);
		if (all.size() > own.size()) Files.write(options, all, StandardCharsets.UTF_8);
	}

	private static String key(String line) { return line.substring(0, Math.max(0, line.indexOf(':'))); }
}
