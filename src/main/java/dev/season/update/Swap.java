package dev.season.update;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Puts a new version into the mods folder, and what belongs to it into the folder for resource packs, after the game has closed; Windows does not let go of the files before.
 * Runs as a small program of its own with the game's Java, so it may use nothing but Java itself, and it has to stay one class.
 * Everything or nothing: if one file cannot be changed, all go back.
 */
public final class Swap {
	/** Inside the pack's own folder: files that wait, files of the version before, what to do, and what happened. */
	static final String NEW = "new", OLD = "old", PLAN = "plan.txt", LOG = "log.txt", FAILED = "failed.txt";

	private Swap() {}

	/** args: number of the game's process, mods folder, folder for resource packs, the pack's own folder */
	public static void main(String[] args) throws Exception {
		Path mods = Path.of(args[1]), resources = Path.of(args[2]), work = Path.of(args[3]);
		var game = ProcessHandle.of(Long.parseLong(args[0]));
		if (game.isPresent()) try { game.get().onExit().get(5, TimeUnit.MINUTES); } catch (java.util.concurrent.TimeoutException e) { log(work, "the game did not close"); return; }
		run(mods, resources, work, 30_000);
	}

	/** Returns whether the new version is in place. {@code patience}: how long to try while a file is still in use. */
	static boolean run(Path mods, Path resources, Path work, long patience) throws IOException {
		Path plan = work.resolve(PLAN), old = work.resolve(OLD);
		if (!Files.exists(plan)) return false;
		List<String> put = new ArrayList<>(), away = new ArrayList<>();
		for (String line : Files.readAllLines(plan)) {
			String[] s = line.split("\t");
			if (s[0].equals("put")) {
				if (!sum(work.resolve(NEW).resolve(s[2])).equals(s[1])) { log(work, s[2] + " is damaged"); Files.delete(plan); return false; }
				put.add(s[2]);
			}
			else if (s[0].equals("out")) away.add(s[1]);
		}
		List<String> moved = new ArrayList<>(), placed = new ArrayList<>();
		try {
			Files.createDirectories(old);
			Files.createDirectories(resources);
			List<String> first = new ArrayList<>(away);
			first.addAll(put);
			for (String name : first) if (Files.exists(place(mods, resources, name))) { move(place(mods, resources, name), old.resolve(name), patience); moved.add(name); }
			for (String name : put) { move(work.resolve(NEW).resolve(name), place(mods, resources, name), patience); placed.add(name); }
		} catch (IOException e) {
			for (String name : placed) try { move(place(mods, resources, name), work.resolve(NEW).resolve(name), patience); } catch (IOException x) { log(work, "back: " + x); }
			for (String name : moved) try { move(old.resolve(name), place(mods, resources, name), patience); } catch (IOException x) { log(work, "back: " + x); }
			Files.writeString(work.resolve(FAILED), "x", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			log(work, "not changed: " + e);
			return false;
		}
		Files.delete(plan);
		Files.deleteIfExists(work.resolve(FAILED));
		log(work, "new: " + put + ", taken out: " + away);
		return true;
	}

	/** Mods are always a .jar and resource packs a .zip, Pack lets nothing else through. */
	private static Path place(Path mods, Path resources, String name) { return (name.endsWith(".zip") ? resources : mods).resolve(name); }

	private static void move(Path from, Path to, long patience) throws IOException {
		for (long until = System.currentTimeMillis() + patience; ; ) {
			try { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING); return; }
			catch (IOException e) {
				if (System.currentTimeMillis() >= until) throw e;
				try { Thread.sleep(200); } catch (InterruptedException x) { throw e; }
			}
		}
	}

	static String sum(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file)) {
			MessageDigest d = MessageDigest.getInstance("SHA-512");
			byte[] b = new byte[65536];
			for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
			return HexFormat.of().formatHex(d.digest());
		} catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
	}

	private static void log(Path work, String what) {
		try { Files.write(work.resolve(LOG), List.of(LocalDateTime.now().withNano(0) + " " + what), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (IOException e) { }
	}
}
