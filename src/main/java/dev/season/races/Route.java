package dev.season.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a track goes. Two routes that are the same are the same race: whatever is in here cannot change without the best times starting over.
 * @param finish without one the start is also the finish, for round courses
 */
public record Route(ResourceKey<Level> dim, boolean boats, int laps, Plate start, List<Plate> checkpoints, Optional<Plate> finish) {
	/** Two digits fit on a plate. */
	public static final int MOST = 99;
	public static final int MOST_LAPS = 20, MOST_REACH = 7;
	/** How many blocks beside a plate count at first in a boat race: nobody steers a boat over a single block at full speed. */
	public static final int BOAT_REACH = 2;

	/**
	 * One plate on the ground.
	 * @param facing where the race goes on from here, so nobody looks at a wall after a fall
	 * @param reach how many blocks beside the plate still count
	 */
	public record Plate(BlockPos pos, Direction facing, int reach) {
		public static final Codec<Plate> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("pos").forGetter(Plate::pos), Direction.CODEC.optionalFieldOf("facing", Direction.NORTH).forGetter(Plate::facing),
			Codec.INT.optionalFieldOf("reach", 0).forGetter(Plate::reach)).apply(i, Plate::new));

		/** Whoever comes through here has passed the plate. A jump over it counts too. */
		public AABB zone() { return new AABB(pos).inflate(reach, 0, reach).setMinY(pos.getY() - 0.6).setMaxY(pos.getY() + (reach > 0 ? 4 : 3)); }

		/** Whether somebody who was at {@code from} and is at {@code to} now came through. In a boat on ice a tick can be longer than the plate is wide. */
		public boolean crossed(Vec3 from, Vec3 to) {
			// A little wider than the feet, so touching the edge with a shoe is enough.
			AABB z = zone().inflate(0.25, 0, 0.25);
			return z.contains(to) || z.clip(from, to).isPresent();
		}
		public Vec3 spot() { return Vec3.atBottomCenterOf(pos).add(0, 0.0625, 0); }
		public float yaw() { return facing.toYRot(); }
		Plate reach(int blocks) { return new Plate(pos, facing, Mth.clamp(blocks, 0, MOST_REACH)); }
	}

	public static final Codec<Route> CODEC = RecordCodecBuilder.create(i -> i.group(ResourceKey.codec(Registries.DIMENSION).fieldOf("dim").forGetter(Route::dim), Codec.BOOL.optionalFieldOf("boats", false).forGetter(Route::boats),
		Codec.INT.optionalFieldOf("laps", 1).forGetter(Route::laps), Plate.CODEC.fieldOf("start").forGetter(Route::start), Plate.CODEC.listOf().optionalFieldOf("checkpoints", List.of()).forGetter(Route::checkpoints),
		Plate.CODEC.optionalFieldOf("finish").forGetter(Route::finish)).apply(i, Route::new));

	public Course course() { return new Course(checkpoints.size(), laps); }
	public Plate end() { return finish.orElse(start); }

	/** The plate for a number from {@link Course}: -1 is the start, after the last checkpoint comes the finish. */
	public Plate plate(int n) { return n < 0 ? start : n < checkpoints.size() ? checkpoints.get(n) : end(); }

	/** 0 for the start, 1 and up for the checkpoints, -1 for the finish, or null if no plate of this track is there. */
	public Integer number(BlockPos pos) {
		if (start.pos.equals(pos)) return 0;
		if (finish.isPresent() && finish.get().pos.equals(pos)) return -1;
		for (int i = 0; i < checkpoints.size(); i++) if (checkpoints.get(i).pos.equals(pos)) return i + 1;
		return null;
	}

	/** Why nobody can race here yet, in one sentence, or nothing. */
	public String problem() {
		if (checkpoints.isEmpty() && finish.isEmpty()) return "A track needs a finish, or a checkpoint to go around.";
		return "";
	}

	/** Blocks from plate to plate as the crow flies, for one lap. */
	public int length() {
		double sum = 0;
		Vec3 at = start.spot();
		for (int i = 0; i <= checkpoints.size(); i++) { Vec3 next = plate(i).spot(); sum += at.distanceTo(next); at = next; }
		return (int) Math.round(sum);
	}

	/** Whether somebody got from one place to the other within a tick by something else than their own feet. A bad connection can hold back a second of running, and falls are fast. */
	static boolean carried(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from);
		return way.horizontalDistanceSqr() > 10 * 10 || way.y > 10 || way.y < -40;
	}

	/** Everything within this is still at the track; farther away nobody is racing any more. */
	public AABB area() {
		AABB box = new AABB(start.pos);
		for (int i = 0; i <= checkpoints.size(); i++) box = box.minmax(new AABB(plate(i).pos));
		return box.inflate(64);
	}

	// ---- changing it ----

	Route laps(int n) { return new Route(dim, boats, Mth.clamp(n, 1, MOST_LAPS), start, checkpoints, finish); }
	/** Plates that nobody has made wider or narrower yet get the width that suits it. */
	Route boats(boolean b) {
		if (b == boats) return this;
		UnaryOperator<Plate> fit = p -> p.reach == (b ? 0 : BOAT_REACH) ? p.reach(b ? BOAT_REACH : 0) : p;
		return new Route(dim, b, laps, fit.apply(start), checkpoints.stream().map(fit).toList(), finish.map(fit));
	}
	Route finish(Plate p) { return new Route(dim, boats, laps, start, checkpoints, Optional.ofNullable(p)); }
	private Route list(List<Plate> l) { return new Route(dim, boats, laps, start, List.copyOf(l), finish); }
	/** A plate as it is when it joins this track. */
	Plate fresh(BlockPos pos, Direction facing) { return new Plate(pos.immutable(), facing, boats ? BOAT_REACH : 0); }
	/** Behind the last one. */
	Route add(Plate p) { List<Plate> l = new ArrayList<>(checkpoints); l.add(p); return list(l); }

	/** Without the plate at this place; the numbers behind it move up. The start cannot be taken out. */
	Route without(BlockPos pos) {
		Integer n = number(pos);
		if (n == null || n == 0) return this;
		if (n == -1) return finish(null);
		List<Plate> l = new ArrayList<>(checkpoints);
		l.remove(n - 1);
		return list(l);
	}

	/** Swaps checkpoint {@code i} (from 0) with the one before (-1) or after it (+1). */
	Route move(int i, int by) {
		int to = i + by;
		if (i < 0 || to < 0 || i >= checkpoints.size() || to >= checkpoints.size()) return this;
		List<Plate> l = new ArrayList<>(checkpoints);
		l.set(i, l.set(to, l.get(i)));
		return list(l);
	}

	/** @param n as in {@link #plate} */
	Route reach(int n, int blocks) {
		if (n < 0) return new Route(dim, boats, laps, start.reach(blocks), checkpoints, finish);
		if (n >= checkpoints.size()) return finish.isPresent() ? finish(finish.get().reach(blocks)) : reach(-1, blocks);
		List<Plate> l = new ArrayList<>(checkpoints);
		l.set(n, l.get(n).reach(blocks));
		return list(l);
	}
}
