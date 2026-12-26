package dev.season.museum;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One kind of thing the museum collects.
 * @param id "minecraft:diamond", or "minecraft:goat_horn/ponder_goat_horn" where the variant matters
 * @param pay dollars for whoever brings the first one of this world
 */
public record Exhibit(String id, Wing wing, long pay) {
	/** On its own, because the wings make their exhibits while they are made themselves. */
	private static final class Catalogue {
		static final Map<String, Exhibit> ALL = new LinkedHashMap<>();
		static { for (Wing w : Wing.values()) for (Exhibit e : w.things) if (ALL.put(e.id, e) != null) throw new IllegalStateException("Twice in the museum: " + e.id); }
	}

	public static List<Exhibit> all() { return List.copyOf(Catalogue.ALL.values()); }
	/** The exhibit with this id, or null. */
	public static Exhibit of(String id) { return Catalogue.ALL.get(id); }
	public static List<String> ids() { return List.copyOf(Catalogue.ALL.keySet()); }

	public String item() { int cut = id.indexOf('/'); return cut < 0 ? id : id.substring(0, cut); }
	/** Empty if every one of these items is the same. */
	public String variant() { int cut = id.indexOf('/'); return cut < 0 ? "" : id.substring(cut + 1); }

	/** How rare it is, in words for the plate and the menus. */
	public Rank rank() { return Arrays.stream(Rank.values()).filter(r -> pay >= r.from).reduce((a, b) -> b).orElse(Rank.COMMON); }

	public enum Rank {
		COMMON("common", 0), UNCOMMON("uncommon", 50), RARE("rare", 150), VERY_RARE("very rare", 400), LEGEND("legendary", 1000);
		public final String title;
		public final long from;
		Rank(String title, long from) { this.title = title; this.from = from; }
	}
}
