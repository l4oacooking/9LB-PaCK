package dev.season.concerts;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AreaTest {
	@Test void cornersInAnyOrder() {
		Area a = Area.of(5, 70, -3, 2, 64, 9);
		assertEquals(new Area(2, 64, -3, 5, 70, 9), a);
		assertEquals("4 x 7 x 13", a.size());
		assertEquals(4 * 7 * 13, a.volume());
		assertTrue(a.has(2, 64, -3) && a.has(5, 70, 9));
		assertFalse(a.has(6, 64, 0));
	}

	@Test void sizeIsLimitedWithoutOverflow() {
		assertTrue(Area.of(0, 0, 0, 23, 11, 23).fits());
		assertFalse(Area.of(0, 0, 0, 24, 11, 23).fits());
		assertFalse(Area.of(0, 0, 0, 23, 12, 23).fits());
		assertFalse(Area.of(Integer.MIN_VALUE, 0, 0, Integer.MAX_VALUE, 0, 0).fits());
		assertFalse(Area.of(0, 0, Integer.MIN_VALUE, 0, 0, Integer.MAX_VALUE).fits());
	}

	@Test void turningKeepsEveryCellExactlyOnce() {
		int w = 5, d = 3;
		for (int turns = 0; turns < 4; turns++) {
			Area to = Area.placed(100, 60, 200, w, 1, d, turns);
			Set<List<Integer>> seen = new HashSet<>();
			for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
				int nx = 100 + Area.turnX(x, z, w, d, turns), nz = 200 + Area.turnZ(x, z, w, d, turns);
				assertTrue(to.has(nx, 60, nz), "outside after " + turns);
				assertTrue(seen.add(List.of(nx, nz)), "two cells in one place after " + turns);
			}
			assertEquals(w * d, seen.size());
		}
	}

	@Test void oneTurnGoesFromNorthToEast() {
		// The cell in the middle of the north edge lies in the middle of the east edge after one turn.
		assertEquals(2, Area.turnX(2, 0, 5, 3, 1));
		assertEquals(2, Area.turnZ(2, 0, 5, 3, 1));
		assertEquals(4, Area.turnX(0, 1, 3, 5, 1) + 1);
	}

	@Test void fourTurnsAreNone() {
		for (int x = 0; x < 7; x++) for (int z = 0; z < 4; z++) {
			int a = x, b = z, w = 7, d = 4;
			for (int i = 0; i < 4; i++) { int na = Area.turnX(a, b, w, d, 1), nb = Area.turnZ(a, b, w, d, 1), t = w; a = na; b = nb; w = d; d = t; }
			assertEquals(x, a);
			assertEquals(z, b);
		}
	}

	@Test void turningTwiceIsLikeTwoSingleTurns() {
		int w = 6, d = 9;
		for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
			int a = Area.turnX(x, z, w, d, 1), b = Area.turnZ(x, z, w, d, 1);
			assertEquals(Area.turnX(x, z, w, d, 2), Area.turnX(a, b, d, w, 1));
			assertEquals(Area.turnZ(x, z, w, d, 2), Area.turnZ(a, b, d, w, 1));
			assertEquals(Area.turnX(x, z, w, d, 3), Area.turnX(a, b, d, w, 2));
			assertEquals(Area.turnZ(x, z, w, d, 3), Area.turnZ(a, b, d, w, 2));
		}
	}

	@Test void exactPlacesTurnWithTheirCell() {
		int w = 6, d = 9;
		for (int turns = 0; turns < 4; turns++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
			assertEquals(Area.turnX(x, z, w, d, turns) + .5, Area.turnX(x + .5, z + .5, w, d, turns), 1e-9);
			assertEquals(Area.turnZ(x, z, w, d, turns) + .5, Area.turnZ(x + .5, z + .5, w, d, turns), 1e-9);
		}
	}

	@Test void unfoldsAheadOfThePlayer() {
		// Looking south from z = 10: everything has z of 10 and more, the middle is in front.
		for (int turns = 0; turns < 4; turns++) for (int look = 0; look < 4; look++) {
			int[] c = Area.ahead(10, 10, look, 7, 4, turns);
			Area a = Area.placed(c[0], 0, c[1], 7, 1, 4, turns);
			assertTrue(a.has(10, 0, 10), "the pointed block is on the near edge");
			switch (look) {
				case 0 -> assertEquals(10, a.z0());
				case 1 -> assertEquals(10, a.x1());
				case 2 -> assertEquals(10, a.z1());
				default -> assertEquals(10, a.x0());
			}
		}
	}

	@Test void meeting() {
		Area a = Area.of(0, 0, 0, 4, 4, 4);
		assertTrue(a.meets(a) && a.meets(Area.of(4, 4, 4, 9, 9, 9)) && Area.of(-9, 2, 2, 9, 2, 2).meets(a));
		assertFalse(a.meets(Area.of(5, 0, 0, 9, 4, 4)) || a.meets(Area.of(0, 5, 0, 4, 9, 4)) || a.meets(Area.of(0, 0, -9, 4, 4, -1)));
	}

	@Test void distanceToTheBox() {
		Area a = Area.of(0, 0, 0, 9, 9, 9);
		assertEquals(0, a.far(5, 5, 5));
		assertEquals(3, a.far(13, 5, 5), 1e-9);
		assertEquals(5, a.far(-3, 14, 5), 1e-9);
	}

	@Test void boxesCoverExactlyTheFullCells() {
		Random random = new Random(4);
		for (int round = 0; round < 60; round++) {
			int w = 1 + random.nextInt(9), h = 1 + random.nextInt(6), d = 1 + random.nextInt(9);
			boolean[] full = new boolean[w * h * d];
			for (int i = 0; i < full.length; i++) full[i] = random.nextInt(4) > 0;
			int[] times = new int[full.length];
			for (int[] b : Boxes.of(full, w, h, d)) for (int y = b[1]; y < b[1] + b[4]; y++) for (int z = b[2]; z < b[2] + b[5]; z++) for (int x = b[0]; x < b[0] + b[3]; x++) times[(y * d + z) * w + x]++;
			for (int i = 0; i < full.length; i++) assertEquals(full[i] ? 1 : 0, times[i]);
		}
	}

	@Test void aFullBoxIsOneBoxAndManyCrumbsBecomeFew() {
		boolean[] full = new boolean[24 * 12 * 24];
		java.util.Arrays.fill(full, true);
		assertEquals(1, Boxes.of(full, 24, 12, 24).size());
		for (int i = 0; i < full.length; i++) full[i] = (i % 24 + i / 24 % 24 + i / 576) % 2 == 0;
		List<int[]> boxes = Boxes.of(full, 24, 12, 24);
		assertTrue(boxes.size() <= 864, "" + boxes.size());
		for (int[] b : boxes) assertTrue(b[0] + b[3] <= 24 && b[1] + b[4] <= 12 && b[2] + b[5] <= 24);
	}
}
