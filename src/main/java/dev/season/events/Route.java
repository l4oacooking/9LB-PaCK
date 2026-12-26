package dev.season.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.ToDoubleFunction;

/** Places and roads on the map, seen from above, that stay away from people's homes. */
public final class Route {
	public record Spot(double x, double z) {
		double far(double ox, double oz) { return Math.hypot(ox - x, oz - z); }
	}
	/** A square nothing may touch. {@code half} = blocks to each side. */
	record Closed(double x, double z, double half) {
		boolean has(double px, double pz) { return Math.abs(px - x) <= half && Math.abs(pz - z) <= half; }
	}

	private Route() {}

	/** Somewhere between {@code near} and {@code far} blocks from the middle, or null if everything there is closed. */
	static Spot spot(Random random, Spot middle, double near, double far, List<Closed> closed) {
		for (int i = 0; i < 60; i++) {
			double a = random.nextDouble() * Math.PI * 2, d = near + random.nextDouble() * (far - near);
			Spot s = new Spot(Math.floor(middle.x + Math.cos(a) * d), Math.floor(middle.z + Math.sin(a) * d));
			if (closed.stream().noneMatch(c -> c.has(s.x, s.z))) return s;
		}
		return null;
	}

	/** Whether the straight line from a to b touches the square. */
	static boolean touches(Spot a, Spot b, Closed c) {
		double from = 0, to = 1;
		double[] p = {a.x - c.x, a.z - c.z}, d = {b.x - a.x, b.z - a.z};
		for (int i = 0; i < 2; i++) {
			if (Math.abs(d[i]) < 1e-9) { if (Math.abs(p[i]) > c.half) return false; continue; }
			double t1 = (-c.half - p[i]) / d[i], t2 = (c.half - p[i]) / d[i];
			from = Math.max(from, Math.min(t1, t2));
			to = Math.min(to, Math.max(t1, t2));
		}
		return from <= to;
	}

	static boolean free(List<Spot> route, List<Closed> closed) {
		for (int i = 1; i < route.size(); i++) for (Closed c : closed) if (touches(route.get(i - 1), route.get(i), c)) return false;
		return true;
	}

	/**
	 * A road with one bend that passes the middle of the players at some distance, so that everybody has a chance to be there in time.
	 * @param cost how bad the way is, like the water on it; the best of many is taken @return null if homes are in the way everywhere
	 */
	static List<Spot> road(Random random, Spot middle, double length, List<Closed> closed, ToDoubleFunction<List<Spot>> cost) {
		List<Spot> best = null;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < 90; i++) {
			// Later tries go around in a wider circle.
			double a = random.nextDouble() * Math.PI * 2, bend = (random.nextDouble() - .5) * 1.1, by = 30 + random.nextDouble() * (60 + i * 3), half = length / 2;
			Spot turn = new Spot(middle.x + Math.cos(a + Math.PI / 2) * by, middle.z + Math.sin(a + Math.PI / 2) * by);
			List<Spot> r = List.of(round(turn.x + Math.cos(a) * half, turn.z + Math.sin(a) * half), round(turn.x, turn.z), round(turn.x + Math.cos(a + Math.PI + bend) * half, turn.z + Math.sin(a + Math.PI + bend) * half));
			if (!free(r, closed)) continue;
			double c = cost.applyAsDouble(r);
			if (c < least) { least = c; best = r; }
			if (least <= 0) break;
		}
		return best;
	}

	private static Spot round(double x, double z) { return new Spot(Math.floor(x) + .5, Math.floor(z) + .5); }

	static double length(List<Spot> route) {
		double all = 0;
		for (int i = 1; i < route.size(); i++) all += route.get(i - 1).far(route.get(i).x, route.get(i).z);
		return all;
	}

	/** The place after {@code done} blocks. */
	static Spot along(List<Spot> route, double done) {
		for (int i = 1; i < route.size(); i++) {
			Spot a = route.get(i - 1), b = route.get(i);
			double l = a.far(b.x, b.z);
			if (done <= l) { double t = l == 0 ? 0 : Math.max(0, done) / l; return new Spot(a.x + (b.x - a.x) * t, a.z + (b.z - a.z) * t); }
			done -= l;
		}
		return route.getLast();
	}

	/** How many blocks of the road are behind whoever is at this place. */
	static double done(List<Spot> route, double x, double z) {
		double best = Double.MAX_VALUE, at = 0, before = 0;
		for (int i = 1; i < route.size(); i++) {
			Spot a = route.get(i - 1), b = route.get(i);
			double l = a.far(b.x, b.z), t = l == 0 ? 0 : Math.clamp(((x - a.x) * (b.x - a.x) + (z - a.z) * (b.z - a.z)) / (l * l), 0, 1);
			double far = Math.hypot(a.x + (b.x - a.x) * t - x, a.z + (b.z - a.z) * t - z);
			if (far < best) { best = far; at = before + t * l; }
			before += l;
		}
		return at;
	}

	/** Places every {@code step} blocks along the road. */
	static List<Spot> samples(List<Spot> route, double step) {
		List<Spot> out = new ArrayList<>();
		for (double d = 0, l = length(route); d <= l; d += step) out.add(along(route, d));
		return out;
	}
}
