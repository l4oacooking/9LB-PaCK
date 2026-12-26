package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class CartPathTest {
	/** The land as a picture: digits = height, ~ = water, H = home, ? = not loaded. x goes right, z goes down. */
	private record Picture(String... rows) implements CartPath.Land {
		char at(int x, int z) { return z < 0 || z >= rows.length || x < 0 || x >= rows[z].length() ? '?' : rows[z].charAt(x); }
		@Override public int height(int x, int z) { char c = at(x, z); return c == '?' ? CartPath.UNKNOWN : Character.isDigit(c) ? 60 + c - '0' : 60; }
		@Override public boolean water(int x, int z) { return at(x, z) == '~'; }
		@Override public boolean closed(int x, int z) { return at(x, z) == 'H'; }
	}

	private static void connected(List<CartPath.Step> way) {
		for (int i = 1; i < way.size(); i++) assertTrue(Math.abs(way.get(i).x() - way.get(i - 1).x()) <= 1 && Math.abs(way.get(i).z() - way.get(i - 1).z()) <= 1, "a jump at " + i);
	}

	@Test void straightOverALevelField() {
		List<CartPath.Step> way = CartPath.find(new Picture("00000000", "00000000", "00000000"), 0, 1, 7, 1, 10);
		assertEquals(8, way.size());
		assertEquals(new CartPath.Step(0, 60, 1), way.getFirst());
		assertEquals(new CartPath.Step(7, 60, 1), way.getLast());
	}

	@Test void aroundAWall() {
		Picture p = new Picture("0000000000", "0000900000", "0000900000", "0000900000", "0000900000");
		List<CartPath.Step> way = CartPath.find(p, 1, 4, 8, 4, 10);
		connected(way);
		assertEquals(new CartPath.Step(8, 60, 4), way.getLast());
		assertTrue(way.stream().allMatch(s -> s.y() == 60), "it climbed the wall");
	}

	@Test void overALowStepButNotAroundTheWorld() {
		Picture p = new Picture("0000100000", "0000100000", "0000100000");
		assertTrue(CartPath.find(p, 0, 1, 9, 1, 12).stream().anyMatch(s -> s.y() == 61));
	}

	@Test void neverThroughAHome() {
		Picture p = new Picture("000HHH000", "000HHH000", "000HHH000", "000000000");
		List<CartPath.Step> way = CartPath.find(p, 0, 1, 8, 1, 12);
		connected(way);
		assertEquals(8, way.getLast().x());
		assertTrue(way.stream().noneMatch(s -> p.closed(s.x(), s.z())));
		Picture full = new Picture("000HHH000", "000HHH000", "000HHH000");
		assertTrue(CartPath.find(full, 0, 1, 8, 1, 12).stream().noneMatch(s -> full.closed(s.x(), s.z())), "it stops before it");
	}

	@Test void outOfAHomeThatIsNewOnTheRoad() {
		Picture p = new Picture("HHH000", "HHH000", "HHH000");
		assertEquals(5, CartPath.find(p, 1, 1, 5, 1, 12).getLast().x());
	}

	@Test void waterOnlyIfThereIsNothingElse() {
		Picture bridge = new Picture("000~~000", "000~~000", "00000000", "000~~000");
		assertTrue(CartPath.find(bridge, 0, 0, 7, 0, 12).stream().noneMatch(s -> bridge.water(s.x(), s.z())));
		Picture river = new Picture("000~~000", "000~~000", "000~~000");
		assertEquals(7, CartPath.find(river, 0, 1, 7, 1, 12).getLast().x());
	}

	@Test void asFarAsItCanBeSeen() {
		List<CartPath.Step> way = CartPath.find(new Picture("000000????"), 0, 0, 9, 0, 12);
		assertEquals(5, way.getLast().x());
		assertTrue(CartPath.find(new Picture("?000"), 0, 0, 3, 0, 5).isEmpty(), "it does not even know where it stands");
	}
}
