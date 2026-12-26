package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArenaGamesTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

	// ---- spleef ----

	@Test void floorsAreBiggerForMorePlayers() {
		assertTrue(SnowFloor.radius(8) > SnowFloor.radius(2));
		assertEquals(SnowFloor.radius(200), SnowFloor.radius(12), "but not without end");
	}

	@Test void floorsGetSmallerAfterAWhile() {
		int full = 16, last = full;
		assertEquals(full, SnowFloor.reach(full, SnowFloor.CALM - 1));
		assertEquals(full - 1, SnowFloor.reach(full, SnowFloor.CALM));
		for (int t = 0; t < 20000; t++) { int now = SnowFloor.reach(full, t); assertTrue(now <= last && last - now <= 1, "one ring at a time"); last = now; }
		assertEquals(SnowFloor.LEAST, last);
	}

	// ---- pig race ----

	@Test void onceAroundIsOneLap() {
		double sum = 0, x = 0, z = -8.5;
		// Walks along the middle of the way in small steps.
		double from = PigTrack.along(x, z);
		assertEquals(0, from, .01);
		int steps = 4000;
		for (int i = 1; i <= steps; i++) {
			double[] p = PigTrack.point(PigTrack.LAP * i / steps, 0);
			double to = PigTrack.along(p[0], p[1]);
			sum += PigTrack.step(from, to);
			from = to;
		}
		assertEquals(PigTrack.LAP, sum, .5);
	}

	@Test void turningAroundAtTheLineCountsBackwards() {
		double before = PigTrack.along(-1, -8.5), after = PigTrack.along(1, -8.5);
		assertEquals(2, PigTrack.step(before, after), .01);
		assertEquals(-2, PigTrack.step(after, before), .01);
	}

	@Test void aPointOnTheWayIsWhereItSays() {
		for (double s = 0; s < PigTrack.LAP; s += 1.7) for (double side : new double[] { -3, 0, 3 }) {
			double[] p = PigTrack.point(s, side);
			assertEquals(8.5 + side, PigTrack.away(p[0], p[1]), .01);
			assertEquals(0, PigTrack.step(s, PigTrack.along(p[0], p[1])), .02);
		}
	}

	@Test void theFenceIsClosedAndNothingBlocksTheWholeWay() {
		for (int x = -45; x <= 45; x++) for (int z = -25; z <= 25; z++) {
			PigTrack.Tile t = PigTrack.at(x, z);
			if (!way(t)) continue;
			for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
				PigTrack.Tile n = PigTrack.at(x + d[0], z + d[1]);
				assertTrue(way(n) || n == PigTrack.Tile.FENCE || n == PigTrack.Tile.HAY, "no hole in the fence at " + (x + d[0]) + " " + (z + d[1]) + ": " + n);
			}
		}
		// From the line all around and back to it on foot, without ever climbing over hay.
		var seen = new HashSet<List<Integer>>();
		var todo = new java.util.ArrayDeque<List<Integer>>(List.of(List.of(1, -8)));
		while (!todo.isEmpty()) {
			List<Integer> at = todo.poll();
			if (!way(PigTrack.at(at.get(0), at.get(1))) || at.get(0) == 0 && at.get(1) < 0 || !seen.add(at)) continue;
			for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) todo.add(List.of(at.get(0) + d[0], at.get(1) + d[1]));
		}
		assertTrue(seen.contains(List.of(-1, -8)), "the way leads around to the other side of the line");
	}

	private static boolean way(PigTrack.Tile t) { return t == PigTrack.Tile.SAND || t == PigTrack.Tile.LINE || t == PigTrack.Tile.BOOST || t == PigTrack.Tile.MUD; }

	@Test void thereIsSomethingToDoOnTheWay() {
		var all = new HashSet<PigTrack.Tile>();
		for (int x = -45; x <= 45; x++) for (int z = -25; z <= 25; z++) all.add(PigTrack.at(x, z));
		assertTrue(all.containsAll(List.of(PigTrack.Tile.BOOST, PigTrack.Tile.MUD, PigTrack.Tile.HAY, PigTrack.Tile.LINE, PigTrack.Tile.FENCE)));
	}

	// ---- build battle ----

	@Test void plotsNeverTouch() {
		for (int n = 1; n <= 12; n++) {
			Plots p = new Plots(n);
			for (int i = 0; i < n; i++) {
				assertTrue(Math.abs(p.x(i)) + Plots.HALF < p.radius() && Math.abs(p.z(i)) + Plots.HALF < p.radius(), "inside the border");
				for (int j = 0; j < i; j++) assertTrue(Math.max(Math.abs(p.x(i) - p.x(j)), Math.abs(p.z(i) - p.z(j))) >= Plots.STEP, n + " plots");
			}
		}
	}

	@Test void whatBelongsToAPlot() {
		Plots p = new Plots(4);
		int x = p.x(1), z = p.z(1);
		assertTrue(p.inside(1, x + Plots.HALF, 0, z - Plots.HALF));
		assertFalse(p.inside(1, x + Plots.HALF + 1, 0, z));
		assertFalse(p.inside(0, x, 0, z));
		assertFalse(p.inside(1, x, -Plots.DEEP, z), "the bottom stays");
		assertFalse(p.inside(1, x, Plots.HIGH + 1, z));
	}

	@Test void starsCountByTheirAverage() {
		Stars s = new Stars();
		assertFalse(s.vote(A, A, 5), "not for oneself");
		assertFalse(s.vote(A, B, 6));
		assertFalse(s.vote(A, B, 0));
		assertTrue(s.vote(A, B, 2));
		assertTrue(s.vote(A, B, 4), "one may change one's mind");
		assertTrue(s.vote(C, B, 5));
		assertTrue(s.vote(B, A, 4));
		assertEquals(4.5, s.average(B));
		assertEquals(4, s.given(A, B));
		assertEquals(2, s.count(B));
		assertEquals(List.of(B, A, C), s.order(List.of(C, A, B)));
		assertEquals(List.of(B), s.winners(List.of(A, B, C)));
	}

	@Test void severalCanWinAndWithoutVotesNobody() {
		Stars s = new Stars();
		assertEquals(List.of(), s.winners(List.of(A, B)));
		s.vote(A, B, 3);
		s.vote(B, A, 3);
		assertEquals(List.of(A, B), s.winners(List.of(A, B)));
	}

	@Test void themes() {
		assertTrue(Themes.ALL.size() >= 60);
		assertEquals(Themes.ALL.size(), new HashSet<>(Themes.ALL).size());
		assertTrue(Themes.ALL.stream().allMatch(t -> t.length() <= 24), "they have to fit on the screen");
	}

	@Test void theFenceAroundThePigsHasNoGaps() {
		for (int x = -45; x <= 45; x++) for (int z = -20; z <= 20; z++) {
			if (PigTrack.at(x, z) != PigTrack.Tile.FENCE) continue;
			int n = 0;
			for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) if (PigTrack.at(x + d[0], z + d[1]) == PigTrack.Tile.FENCE) n++;
			assertTrue(n >= 2, "the fence ends at " + x + ", " + z);
		}
	}
}
