package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class FindsTest {
	@Test void ticksCountOnce() {
		Finds<String> f = new Finds<>(List.of("a", "b"), 5);
		assertTrue(f.tick("a", 2, 10));
		assertFalse(f.tick("a", 2, 20));
		assertFalse(f.tick("x", 2, 20), "not in the game");
		assertFalse(f.tick("a", 5, 20), "no such line on the list");
		assertEquals(1, f.count("a"));
		assertTrue(f.has("a", 2));
		assertFalse(f.has("b", 2));
	}

	@Test void doneWithAllOfThem() {
		Finds<String> f = new Finds<>(List.of("a"), 5);
		for (int i = 0; i < 5; i++) { assertFalse(f.done("a")); f.tick("a", i, i); }
		assertTrue(f.done("a"));
	}

	@Test void theFasterOneIsAheadWithTheSameNumber() {
		Finds<String> f = new Finds<>(List.of("a", "b", "c"), 5);
		assertEquals(List.of(), f.best(), "nobody wins with nothing");
		f.tick("a", 0, 100);
		f.tick("b", 0, 40);
		assertEquals(List.of("b"), f.best());
		assertEquals(List.of("b", "a", "c"), f.standings());
		f.tick("a", 1, 200);
		assertEquals(List.of("a"), f.best());
		f.tick("b", 1, 200);
		assertEquals(2, f.best().size(), "exactly equal");
		f.left("a");
		assertEquals(List.of("b"), f.best());
	}
}
