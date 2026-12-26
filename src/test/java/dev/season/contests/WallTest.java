package dev.season.contests;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WallTest {
	/** A wall drawn from the top row to the bottom row. */
	private static Wall.Area at(int x, int y, String... rows) {
		return Wall.around((r, u) -> { int c = x + r, line = rows.length - 1 - (y + u); return line >= 0 && line < rows.length && c >= 0 && c < rows[line].length() && rows[line].charAt(c) == '#'; });
	}

	@Test void onePanelIsAScreen() { assertEquals(new Wall.Area(0, 0, 1, 1), at(0, 0, "#")); }

	@Test void everyPanelKnowsTheSameRectangle() {
		for (int x = 0; x < 4; x++) for (int y = 0; y < 3; y++) assertEquals(new Wall.Area(-x, -y, 4, 3), at(x, y, "####", "####", "####"));
	}

	@Test void aStepInTheWallMakesTwoScreens() {
		String[] wall = {"##  ", "####", "####"};
		assertEquals(new Wall.Area(-1, -1, 4, 2), at(1, 1, wall));
		assertEquals(new Wall.Area(-1, 0, 2, 1), at(1, 2, wall));
	}

	@Test void aHoleSplitsTheRow() {
		String[] wall = {"###", "# #", "###"};
		assertEquals(new Wall.Area(0, 0, 1, 1), at(0, 1, wall));
		assertEquals(new Wall.Area(0, 0, 3, 1), at(0, 0, wall), "the row below the hole is wider and stands alone");
	}

	@Test void aWallThatIsTooLargeIsCut() {
		assertEquals(new Wall.Area(0, 0, 9, 1), at(0, 0, "#".repeat(11)));
		assertEquals(new Wall.Area(-1, 0, 2, 1), at(10, 0, "#".repeat(11)));
		String[] high = new String[8];
		java.util.Arrays.fill(high, "#");
		assertEquals(new Wall.Area(0, -5, 1, 6), at(0, 5, high));
		assertEquals(new Wall.Area(0, -1, 1, 2), at(0, 7, high));
	}

	/** One more panel at the left end moves every border, so all screens of the wall have to be put in order again. */
	@Test void allScreensOfAWall() {
		assertEquals(java.util.List.of(new Wall.Area(-10, 0, 9, 1), new Wall.Area(-1, 0, 2, 1)), Wall.all((r, u) -> u == 0 && r >= -10 && r <= 0));
		java.util.List<Wall.Area> all = Wall.all((r, u) -> r >= -3 && r < 17 && u >= -7 && u < 1);
		assertEquals(6, all.size());
		assertEquals(20 * 8, all.stream().mapToInt(a -> a.width() * a.height()).sum());
		assertTrue(all.contains(Wall.around((r, u) -> r >= -3 && r < 17 && u >= -7 && u < 1)), "the one that was asked is among them");
	}

	@Test void endlessWallsStop() { assertTrue(Wall.around((r, u) -> true).width() <= Wall.WIDEST); }

	/** Whatever somebody builds: the screens cover every panel once, and all panels of one agree. */
	@Test void everyPanelBelongsToExactlyOneScreen() {
		Random random = new Random(5);
		for (int round = 0; round < 300; round++) {
			int w = 1 + random.nextInt(14), h = 1 + random.nextInt(10);
			double full = .5 + random.nextDouble() * .5;
			boolean[][] on = new boolean[w][h];
			for (boolean[] c : on) for (int y = 0; y < h; y++) c[y] = random.nextDouble() < full;
			Map<Wall.Area, Set<Integer>> screens = new HashMap<>();
			for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) {
				if (!on[x][y]) continue;
				int px = x, py = y;
				Wall.Area a = Wall.around((r, u) -> px + r >= 0 && px + r < w && py + u >= 0 && py + u < h && on[px + r][py + u]);
				screens.computeIfAbsent(new Wall.Area(a.left() + x, a.bottom() + y, a.width(), a.height()), k -> new HashSet<>()).add(x * 100 + y);
			}
			for (var e : screens.entrySet()) {
				Wall.Area a = e.getKey();
				assertTrue(a.width() <= Wall.WIDEST && a.height() <= Wall.HIGHEST);
				Set<Integer> should = new HashSet<>();
				for (int x = 0; x < a.width(); x++) for (int y = 0; y < a.height(); y++) should.add((a.left() + x) * 100 + a.bottom() + y);
				assertEquals(should, e.getValue());
			}
		}
	}
}
