package dev.season.games;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** The three floors: which tiles are still there, and which are about to fall. Heights and places count from the middle of the lowest floor. */
public final class Floors {
	/** @param floor 0 is the highest */
	public record Tile(int floor, int x, int z) {}
	/** What happens to a tile now. {@code cracks} 1 or 2, or 3 = it falls. */
	public record Change(Tile tile, int cracks) {}

	public static final int COUNT = 3, APART = 9;
	/** Nothing falls in the first seconds, so that everybody can run off first. */
	public static final int GRACE = 3 * 20;
	/** From the first crack until it falls. */
	public static final int DELAY = 12;
	/** After this time tiles also fall by themselves, more and more of them. */
	public static final int ROT = 150 * 20;
	private static final double FOOT = .3;

	private final int radius;
	private final Set<Tile> there = new HashSet<>();
	private final Map<Tile, Integer> falling = new HashMap<>();

	public Floors(int radius) {
		this.radius = radius;
		for (int f = 0; f < COUNT; f++) for (int x = -radius(f); x <= radius(f); x++) for (int z = -radius(f); z <= radius(f); z++) if (Math.hypot(x, z) <= radius(f) + .4) there.add(new Tile(f, x, z));
	}

	public static int radius(int players, int most) { return Math.min(most, 9 + players); }
	/** The lower ones are wider, so whoever runs over the edge lands on the next one. */
	public int radius(int floor) { return radius + floor * 3; }
	public static int height(int floor) { return (COUNT - 1 - floor) * APART; }
	public Set<Tile> all() { return Set.copyOf(there); }
	public boolean has(Tile t) { return there.contains(t); }
	public int left(int floor) { return (int) there.stream().filter(t -> t.floor == floor).count(); }

	/** The floor somebody stands on whose feet are this high, or -1 while they jump or fall. */
	public static int floorAt(double y) {
		for (int f = 0; f < COUNT; f++) { double above = y - height(f) - 1; if (above > -.6 && above < .02) return f; }
		return -1;
	}

	/** The tiles under somebody's feet, also under half a foot: standing on an edge does not help. */
	public List<Tile> under(int floor, double x, double z) {
		List<Tile> out = new ArrayList<>();
		for (int i = (int) Math.floor(x - FOOT); i <= (int) Math.floor(x + FOOT); i++) for (int j = (int) Math.floor(z - FOOT); j <= (int) Math.floor(z + FOOT); j++) { Tile t = new Tile(floor, i, j); if (there.contains(t)) out.add(t); }
		return out;
	}

	/** Somebody stands on it. */
	public void step(Tile t, int time) { if (time >= GRACE && there.contains(t)) falling.putIfAbsent(t, time); }

	/** What has to change in the world this tick. */
	public List<Change> tick(int time, Random random) {
		if (time >= ROT && !there.isEmpty()) {
			// One tile per second at first, then faster by one every ten seconds.
			int perSecond = 1 + (time - ROT) / 200;
			int now = perSecond / 20 + (random.nextInt(20) < perSecond % 20 ? 1 : 0);
			if (now > 0) { List<Tile> all = new ArrayList<>(there); for (int i = 0; i < now; i++) step(all.get(random.nextInt(all.size())), time); }
		}
		List<Change> out = new ArrayList<>();
		falling.forEach((t, since) -> {
			int age = time - since;
			if (age == 0) out.add(new Change(t, 1));
			else if (age == DELAY / 2) out.add(new Change(t, 2));
			else if (age >= DELAY) out.add(new Change(t, 3));
		});
		for (Change c : out) if (c.cracks == 3) { falling.remove(c.tile); there.remove(c.tile); }
		return out;
	}
}
