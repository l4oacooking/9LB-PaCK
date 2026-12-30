package dev.season.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What the newest version of the pack consists of ({@code pack.json} on the release page, written by tools/release.cjs), and what a mods folder lacks for it.
 * No Minecraft in here, so that it can be tested.
 * @param news what is new, for the players
 * @param gone file names an older version of the pack had
 * @param resources resource packs. They have a list of their own, because the games of version 0.3.0 and before refuse everything if {@code files} names something that is no mod
 */
public record Pack(String version, String minecraft, String loader, List<String> news, List<Entry> files, List<String> gone, List<Entry> resources, List<String> resourcesGone) {
	/**
	 * @param id the mod in the file; for a resource pack the mod it needs to look right
	 * @param who "all", "lunar" or "others": what Lunar has built in only goes to the others
	 */
	public record Entry(String name, String id, String sha512, long size, String url, String who) {
		/** Made by us, so a player has no version of their own that has to stay. */
		boolean ours() { return id.equals("season") || id.equals("groovebox"); }
		public boolean isFor(boolean lunar) { return !who.equals(lunar ? "others" : "lunar"); }
	}

	/** A file in the mods folder or a resource pack. The id is empty if it is no Fabric mod. */
	public record Have(String name, String id, String sha512) {}

	/** @param out files that make room; they are kept in a folder of their own, never deleted */
	public record Plan(List<Entry> get, List<String> out) { public boolean nothing() { return get.isEmpty() && out.isEmpty(); } }

	private static final long BIGGEST = 200_000_000;

	/** Refuses everything that does not look like our list: a file that could land outside its folder, or one from somewhere else. */
	public static Pack read(String json, List<String> from) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		return new Pack(o.get("version").getAsString(), o.get("minecraft").getAsString(), o.get("loader").getAsString(), strings(o, "news"), entries(o.getAsJsonArray("files"), "jar", "id", from), names(o, "gone", "jar"),
			o.has("resourcepacks") ? entries(o.getAsJsonArray("resourcepacks"), "zip", "needs", from) : List.of(), names(o, "resourcepacksGone", "zip"));
	}

	private static List<Entry> entries(JsonArray list, String ending, String id, List<String> from) {
		List<Entry> files = new ArrayList<>();
		for (JsonElement e : list) {
			JsonObject f = e.getAsJsonObject();
			Entry x = new Entry(name(f.get("name").getAsString(), ending), f.get(id).getAsString(), f.get("sha512").getAsString().toLowerCase(), f.get("size").getAsLong(), f.get("url").getAsString(), f.has("who") ? f.get("who").getAsString() : "all");
			if (!x.sha512.matches("[0-9a-f]{128}")) throw new IllegalArgumentException("no checksum: " + x.name);
			if (x.size <= 0 || x.size > BIGGEST) throw new IllegalArgumentException("size of " + x.name + ": " + x.size);
			if (from.stream().noneMatch(x.url::startsWith)) throw new IllegalArgumentException("from an unknown place: " + x.url);
			files.add(x);
		}
		return List.copyOf(files);
	}

	private static List<String> names(JsonObject o, String key, String ending) { return strings(o, key).stream().map(s -> name(s, ending)).toList(); }

	private static List<String> strings(JsonObject o, String key) {
		List<String> all = new ArrayList<>();
		if (o.get(key) instanceof JsonArray a) for (JsonElement e : a) all.add(e.getAsString());
		return List.copyOf(all);
	}

	private static String name(String s, String ending) {
		if (!s.matches("[A-Za-z0-9][A-Za-z0-9 _.+()\\-]{0,150}\\." + ending)) throw new IllegalArgumentException("not a file name: " + s);
		return s;
	}

	/**
	 * @param mine the version that is running
	 * @param have what lies in the mods folder
	 */
	public Plan plan(String mine, boolean lunar, List<Have> have) {
		int newer = compare(version, mine);
		List<Entry> get = new ArrayList<>();
		Set<String> out = new java.util.LinkedHashSet<>();
		// Somebody who builds the mod has a newer one than everybody else, and keeps it.
		if (newer < 0) return new Plan(List.of(), List.of());
		Set<String> now = new HashSet<>();
		for (Entry e : files) {
			if (!e.isFor(lunar)) continue;
			now.add(e.name);
			List<Have> same = have.stream().filter(h -> h.id.equals(e.id) || h.name.equals(e.name)).toList();
			boolean there = same.stream().anyMatch(h -> h.sha512.equals(e.sha512));
			// In the same version only what is missing is added.
			if (!there && !same.isEmpty()) {
				if (newer == 0) continue;
				// Another version of somebody else's mod, put there by the player: theirs stays.
				if (!e.ours() && same.stream().anyMatch(h -> !h.name.equals(e.name) && !gone.contains(h.name))) continue;
			}
			if (!there) get.add(e);
			if (newer > 0) for (Have h : same) if (!h.sha512.equals(e.sha512) && !h.name.equals(e.name) && (e.ours() || gone.contains(h.name))) out.add(h.name);
		}
		if (newer > 0) for (Have h : have) if (gone.contains(h.name) && !now.contains(h.name)) out.add(h.name);
		return new Plan(List.copyOf(get), List.copyOf(out));
	}

	/**
	 * The same for resource packs. A file keeps its name in every version, so what a player has switched on or off stays that way.
	 * @param have what lies in the folder for resource packs
	 * @param brought names of those that were switched on here before: if one is missing now, the player did not want it
	 */
	public Plan resources(String mine, boolean lunar, List<Have> have, Set<String> brought) {
		int newer = compare(version, mine);
		if (newer < 0) return new Plan(List.of(), List.of());
		Set<String> there = new HashSet<>(), sums = new HashSet<>(), now = new HashSet<>();
		for (Have h : have) { there.add(h.name); sums.add(h.sha512); }
		List<Entry> get = new ArrayList<>();
		for (Entry e : resources) {
			if (!e.isFor(lunar)) continue;
			now.add(e.name);
			// Under whatever name: a player may have had it before.
			if (sums.contains(e.sha512)) continue;
			if (there.contains(e.name) ? newer > 0 : !brought.contains(e.name)) get.add(e);
		}
		return new Plan(List.copyOf(get), newer == 0 ? List.of() : resourcesGone.stream().filter(n -> there.contains(n) && !now.contains(n)).toList());
	}

	/** 0.10.0 is newer than 0.9.1. What is no number counts as 0. */
	public static int compare(String a, String b) {
		String[] x = a.split("[.+\\-]"), y = b.split("[.+\\-]");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int c = Long.compare(number(x, i), number(y, i));
			if (c != 0) return c;
		}
		return 0;
	}
	private static long number(String[] s, int i) { return i < s.length && s[i].matches("\\d{1,15}") ? Long.parseLong(s[i]) : 0; }

	/** Only the files themselves, not what lies in folders below. */
	public static List<Have> look(Path mods) throws IOException {
		List<Have> all = new ArrayList<>();
		try (DirectoryStream<Path> s = Files.newDirectoryStream(mods, "*.jar")) {
			for (Path p : s) if (Files.isRegularFile(p)) all.add(new Have(p.getFileName().toString(), id(p), Swap.sum(p)));
		}
		return all;
	}

	/** Resource packs can be huge. Only one as large as ours can be the same, the others need no checksum. */
	public List<Have> lookAtResources(Path folder) throws IOException {
		List<Have> all = new ArrayList<>();
		if (Files.isDirectory(folder)) try (DirectoryStream<Path> s = Files.newDirectoryStream(folder, "*.zip")) {
			for (Path p : s) if (Files.isRegularFile(p)) { long size = Files.size(p); all.add(new Have(p.getFileName().toString(), "", resources.stream().anyMatch(e -> e.size == size) ? Swap.sum(p) : "")); }
		}
		return all;
	}

	/** The name of the mod in a file, or "". */
	public static String id(Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry e = zip.getEntry("fabric.mod.json");
			if (e == null) return "";
			try (InputStream in = zip.getInputStream(e)) { return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().get("id").getAsString(); }
		} catch (Exception e) { return ""; }
	}
}
