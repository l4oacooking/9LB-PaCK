package dev.season.contests;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.contests.Layout.Box;
import java.util.List;
import org.junit.jupiter.api.Test;

class LayoutTest {
	@Test void cardsStayInsideAndNeverTouch() {
		for (Box in : new Box[] {new Box(2, 3, 140, 92), new Box(0, 0, 12, 90), new Box(5, 5, 140, 12)}) for (int n = 1; n < 20; n++) {
			List<Box> all = Layout.cards(n, in, .8f, 2, 999);
			assertEquals(n, all.size());
			for (Box a : all) {
				assertTrue(a.w() >= 0 && a.x() >= in.x() - .01f && a.right() <= in.right() + .01f && a.y() >= in.y() - .01f && a.bottom() <= in.bottom() + .01f, n + " in " + in + ": " + a);
				assertEquals(a.h() * .8f, a.w(), .01f);
				for (Box b : all) if (a != b) assertTrue(a.right() < b.x() || b.right() < a.x() || a.bottom() < b.y() || b.bottom() < a.y());
			}
		}
	}

	@Test void wideScreensPutCardsSideBySide() {
		assertEquals(1, Layout.cards(4, new Box(0, 0, 140, 20), 1, 2, 999).stream().map(Box::y).distinct().count());
		assertEquals(1, Layout.cards(4, new Box(0, 0, 20, 140), 1, 2, 999).stream().map(Box::x).distinct().count());
		List<Box> three = Layout.cards(3, new Box(0, 0, 40, 40), 1, 0, 999);
		assertEquals(10, three.get(2).x(), .01f, "the last row is in the middle");
	}

	@Test void aSingleCardIsNotLargerThanAllowed() { assertEquals(new Box(45, 45, 10, 10), Layout.cards(1, new Box(0, 0, 100, 100), 1, 2, 10).getFirst()); }
	@Test void noCards() { assertEquals(List.of(), Layout.cards(0, new Box(0, 0, 9, 9), 1, 1, 9)); }

	@Test void longTextsAreBroken() {
		Layout.Lines l = Layout.lines("the best photo of the whole season", String::length, 60, 60, 30, 3);
		assertEquals(3, l.lines().size());
		assertEquals("the best photo of the whole season", String.join(" ", l.lines()));
		assertTrue(l.lines().stream().allMatch(s -> s.length() * l.height() <= 60.01f));
		assertTrue(l.height() * (3 * 1.25f - .25f) <= 60.01f);
	}
	@Test void shortTextsStayOnOneLine() {
		assertEquals(new Layout.Lines(List.of("Alex"), 10), Layout.lines("Alex", String::length, 100, 50, 10, 3));
		assertEquals(1, Layout.lines("Alex wins", String::length, 100, 8, 99, 3).lines().size(), "a low box has no room for two lines");
	}
	@Test void oneVeryLongWord() { assertEquals(1, Layout.lines("a".repeat(50), String::length, 10, 10, 9, 3).height() * 50 / 10, .01f); }
	@Test void nothingToWrite() { assertEquals(List.of(""), Layout.lines("", String::length, 10, 10, 9, 3).lines()); }
}
