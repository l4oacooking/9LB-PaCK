package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.Colosseum.Mat;
import dev.season.games.Colosseum.Spot;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ColosseumTest {
	/** Everything one can reach from the middle without jumping higher than the wall. */
	private static Set<Spot> reach(Colosseum c, boolean open) {
		Set<Spot> bars = new HashSet<>(), seen = new HashSet<>();
		if (open) for (int i = 0; i < 4; i++) bars.addAll(c.bars(i));
		Deque<Spot> todo = new ArrayDeque<>(List.of(new Spot(0, 1, 0)));
		while (!todo.isEmpty()) {
			Spot s = todo.poll();
			if (s.y() < -9 || s.y() > Colosseum.WALL || Math.hypot(s.x(), s.z()) > 60 || c.plan().containsKey(s) && !bars.contains(s) || !seen.add(s)) continue;
			for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) todo.add(new Spot(s.x() + d[0], s.y() + d[1], s.z() + d[2]));
		}
		return seen;
	}

	@Test void nobodyFallsOutAndTheGatesHold() {
		for (int players = 1; players <= 12; players++) {
			Colosseum c = new Colosseum(Colosseum.radius(players));
			for (Spot s : reach(c, false)) assertTrue(Math.hypot(s.x(), s.z()) <= c.radius + 1.5, "a hole at " + s + " with " + players);
		}
	}

	@Test void openGatesLeadToTheMonstersAndNowhereElse() {
		for (int players = 1; players <= 12; players++) {
			Colosseum c = new Colosseum(Colosseum.radius(players));
			Set<Spot> all = reach(c, true);
			for (int side = 0; side < 4; side++) for (int n = 0; n < 6; n++) {
				Spot s = c.spawn(side, n);
				assertTrue(all.contains(s) && all.contains(new Spot(s.x(), s.y() + 1, s.z())), "monsters are stuck at " + s);
				assertTrue(c.plan().containsKey(new Spot(s.x(), 0, s.z())), "no ground at " + s);
				assertTrue(c.outside(s.x() + .5, s.z() + .5));
			}
			for (Spot s : all) assertTrue(Math.hypot(s.x(), s.z()) <= c.radius + 8, "a hole at " + s);
		}
	}

	@Test void theFallenHaveASeatAndMonstersAreBroughtToFreeSand() {
		for (int players = 1; players <= 12; players++) {
			Colosseum c = new Colosseum(Colosseum.radius(players));
			Set<Spot> taken = new HashSet<>();
			for (int n = 0; n < 12; n++) {
				int x = (int) Math.floor(.5 + Math.cos(Colosseum.seat(n)) * (c.radius + Colosseum.SEAT)), z = (int) Math.floor(.5 + Math.sin(Colosseum.seat(n)) * (c.radius + Colosseum.SEAT)), y = Colosseum.WALL + 2;
				assertTrue(c.plan().containsKey(new Spot(x, y - 1, z)), "nothing to sit on, seat " + n + " with " + players);
				assertFalse(c.plan().containsKey(new Spot(x, y, z)) || c.plan().containsKey(new Spot(x, y + 1, z)), "in a wall, seat " + n + " with " + players);
				if (n < 8) assertTrue(taken.add(new Spot(x, y, z)));
			}
			for (int side = 0; side < 4; side++) { Spot s = c.inside(side); assertTrue(reach(c, false).contains(s) && !c.outside(s.x(), s.z())); }
		}
	}

	@Test void nobodyBeginsInAPillarOrTheChest() {
		Map<Spot, Mat> p = new Colosseum(20).plan();
		for (int of = 1; of <= 12; of++) for (int n = 0; n < of; n++) for (double side : new double[] {-.3, .3}) {
			double a = (n + .5) * 2 * Math.PI / of;
			int x = (int) Math.floor(.5 + side + Math.cos(a) * Colosseum.START), z = (int) Math.floor(.5 + side + Math.sin(a) * Colosseum.START);
			assertFalse(p.containsKey(new Spot(x, 1, z)) || p.containsKey(new Spot(x, 2, z)) || x == 0 && z == 0, n + " of " + of);
		}
	}

	@Test void theWallIsLitAndTheGroundIsWhole() {
		Colosseum c = new Colosseum(20);
		Map<Spot, Mat> p = c.plan();
		assertTrue(p.values().stream().filter(m -> m == Mat.LAMP).count() >= 12);
		for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) if (Math.hypot(x, z) <= 20) { assertNotNull(p.get(new Spot(x, 0, z))); assertEquals(Mat.ROCK, p.get(new Spot(x, -2, z)), "monsters blow holes, but not through this"); }
		assertTrue(p.size() < 40000, "too much to build: " + p.size());
		for (int side = 0; side < 4; side++) for (Spot s : c.bars(side)) assertTrue(p.get(s) == Mat.BARS_X || p.get(s) == Mat.BARS_Z);
	}
}
