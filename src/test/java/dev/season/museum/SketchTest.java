package dev.season.museum;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.museum.Land.Ground;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class SketchTest {
	/** Sea in the west, a wood in the north-east, hills in the south-east. */
	private static Land land() {
		return Land.of((x, y) -> (x < 25 ? Ground.WATER : y < 30 ? Ground.TREE : x > 60 && y > 60 ? Ground.ROCK : Ground.GRASS).ordinal(), (x, y) -> x < 25 ? 62 : x > 55 && y > 55 ? 62 + (x + y - 110) * 2 : 64);
	}
	private static final Sketch.Mark MARK = new Sketch.Mark(45.5, 40.5, true, -200, 40);

	private static boolean red(int c) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; return r > 120 && r > g * 2.2 && r > b * 2.2; }
	private static long count(int[] p, int x0, int y0, int x1, int y1, java.util.function.IntPredicate what) {
		long n = 0;
		for (int y = Math.max(0, y0); y < Math.min(Sketch.SIZE, y1); y++) for (int x = Math.max(0, x0); x < Math.min(Sketch.SIZE, x1); x++) if (what.test(p[y * Sketch.SIZE + x])) n++;
		return n;
	}

	@Test void landSurvivesPacking() {
		Land a = land(), b = Land.unpack(a.pack());
		for (int y = 0; y < Land.SIZE; y++) for (int x = 0; x < Land.SIZE; x++) { assertEquals(a.ground(x, y), b.ground(x, y)); assertEquals(a.height(x, y), b.height(x, y)); }
		assertTrue(a.pack().length < 4000, "small enough to send");
		assertEquals(1, b.known());
	}

	@Test void heightsCountFromTheLowestPlace() {
		Land l = Land.of((x, y) -> x == 0 ? 0 : 1, (x, y) -> x == 0 ? -999 : 60 + x * 10);
		assertEquals(0, l.height(1, 5));
		assertEquals(20, l.height(3, 5));
		assertEquals(255, l.height(79, 5), "higher than a byte");
		assertEquals(0, l.height(0, 5), "nothing is known here, so it does not make the rest higher");
		assertEquals(Ground.UNKNOWN, l.ground(0, 5));
		assertEquals(79 / 80.0, l.known(), 1e-9);
	}

	@Test void brokenBytesAreEmptyLand() {
		assertEquals(0, Land.unpack(new byte[0]).known());
		assertEquals(0, Land.unpack(new byte[] { 1, 2, 3, 4 }).known());
		byte[] cut = land().pack();
		assertEquals(0, Land.unpack(Arrays.copyOf(cut, cut.length / 2)).known());
	}

	@Test void everybodySeesTheSamePicture() {
		assertArrayEquals(Sketch.draw(land(), MARK, 7), Sketch.draw(Land.unpack(land().pack()), MARK, 7));
		assertFalse(Arrays.equals(Sketch.draw(land(), MARK, 7), Sketch.draw(land(), MARK, 8)), "but no two maps are the same");
	}

	@Test void theCrossIsWhereTheTreasureIs() {
		int[] p = Sketch.draw(land(), new Sketch.Mark(45.5, 40.5, false, 0, 0), 7);
		int x = Sketch.EDGE + 91, y = Sketch.EDGE + 81;
		assertTrue(red(p[y * Sketch.SIZE + x]), "the middle of the X");
		assertTrue(count(p, x - 8, y - 8, x + 9, y + 9, SketchTest::red) > 40);
		assertEquals(0, count(p, x + 12, y - 30, x + 50, y + 30, SketchTest::red), "no second X beside it");
	}

	@Test void theWayFromTheTownIsOnlyThereIfWanted() {
		int x = Sketch.EDGE + 91, y = Sketch.EDGE + 81;
		int[] with = Sketch.draw(land(), MARK, 7), without = Sketch.draw(land(), new Sketch.Mark(45.5, 40.5, false, -200, 40), 7);
		// The sea is on that side, without ships' sails.
		assertTrue(count(with, x - 40, y - 30, x - 12, y + 30, SketchTest::red) > 5);
		assertEquals(0, count(without, x - 40, y - 30, x - 12, y + 30, SketchTest::red));
	}

	@Test void seaIsBluerThanLand() {
		int[] p = Sketch.draw(land(), MARK, 7);
		long sea = 0, dry = 0;
		for (int y = 60; y < 130; y++) for (int i = 0; i < 20; i++) { int a = p[y * Sketch.SIZE + 30 + i], b = p[y * Sketch.SIZE + 130 + i]; sea += (a & 255) - (a >> 16 & 255); dry += (b & 255) - (b >> 16 & 255); }
		assertTrue(sea > dry + 50 * 1400);
	}

	@Test void thePaperIsTornAtTheEdgeAndWholeInTheMiddle() {
		int[] p = Sketch.draw(land(), MARK, 7);
		assertTrue(count(p, 0, 0, Sketch.SIZE, 3, c -> c == 0) > 50);
		assertEquals(0, count(p, Sketch.EDGE + 12, Sketch.EDGE + 12, Sketch.SIZE - Sketch.EDGE - 12, Sketch.SIZE - Sketch.EDGE - 12, c -> c >>> 24 != 255));
	}

	/** Strange places: nothing loaded, only sea, the X at the very edge, the town exactly at the X. */
	@Test void oddLandsDoNotBreakIt() {
		Sketch.Mark[] marks = { MARK, new Sketch.Mark(0, 0, true, 0, 0), new Sketch.Mark(80, 80, true, 80, -1e6), new Sketch.Mark(40, 40, true, 40.01, 40) };
		for (Ground g : Ground.values()) assertEquals(Sketch.SIZE * Sketch.SIZE, Sketch.draw(Land.of((x, y) -> g.ordinal(), (x, y) -> (x * 7 + y * 3) % 90), marks[g.ordinal() % marks.length], 99).length, g.name());
	}
}
