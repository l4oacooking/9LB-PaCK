package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BoxTest {
	@Test void everyCellOnceFromTheTopAndAlwaysBesideTheLast() {
		for (Box b : new Box[] { Box.of(5, 60, -3, 0, 57, 4), Box.of(0, 0, 0, 0, 0, 0), Box.of(-2, 3, 1, 4, 9, 2), Box.of(1, 1, 1, 1, 6, 5), new Box(0, 0, 0, 2, 2, 2) }) {
			Set<String> seen = new HashSet<>();
			int[] last = null;
			for (long n = 0; n < b.cells(); n++) {
				int[] c = b.cell(n);
				assertTrue(b.has(c[0], c[1], c[2]), b + " cell " + n + " = " + Arrays.toString(c));
				assertTrue(seen.add(Arrays.toString(c)), "twice: " + Arrays.toString(c));
				if (last != null) {
					assertTrue(c[1] <= last[1], "went up");
					assertEquals(1, Math.abs(c[0] - last[0]) + Math.abs(c[1] - last[1]) + Math.abs(c[2] - last[2]), b + " jump at " + n);
				}
				last = c;
			}
			assertEquals(b.cells(), seen.size());
		}
	}

	@Test void cornersInAnyOrder() {
		assertEquals(new Box(-4, 10, 2, 7, 20, 9), Box.of(7, 10, 9, -4, 20, 2));
		assertEquals(12, Box.of(7, 10, 9, -4, 20, 2).w());
	}

	@Test void growsOnlyInsideTheWorld() {
		Box b = new Box(0, 60, 0, 5, 60, 5);
		assertEquals(new Box(0, 50, 0, 5, 63, 5), b.grown(3, 10, -64, 319));
		assertEquals(new Box(0, -64, 0, 5, 319, 5), b.grown(9999, 9999, -64, 319));
	}

	@Test void higherAndDeeperStayInSight() {
		assertArrayEquals(new int[] { 3, 10 }, Box.room(5, 3, 10));
		assertArrayEquals(new int[] { 54, 0 }, Box.room(10, 54, 20), "first the height, then what is left for the depth");
		assertArrayEquals(new int[] { 24, 0 }, Box.room(40, 54, 0), "the second corner was moved after the box had been made higher");
		assertArrayEquals(new int[] { 0, 0 }, Box.room(64, 9, 9));
		assertArrayEquals(new int[] { 0, 0 }, Box.room(9999, -5, Integer.MAX_VALUE), "a box that is too high already");
	}

	@Test void tooBigIsTooBig() {
		assertTrue(new Box(0, 0, 0, 63, 63, 63).fits());
		assertFalse(new Box(0, 0, 0, 64, 1, 1).fits());
		assertFalse(new Box(0, 0, 0, 1, 64, 1).fits());
	}

	@Test void theNearestWayOut() {
		double[] out = new double[2];
		new Box(0, 0, 0, 9, 5, 9).edge(1.5, 5, out);
		assertArrayEquals(new double[] { -0.7, 5 }, out, 1e-9);
		new Box(0, 0, 0, 9, 5, 9).edge(5, 9.5, out);
		assertArrayEquals(new double[] { 5, 10.7 }, out, 1e-9);
	}
}
