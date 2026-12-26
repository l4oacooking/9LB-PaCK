package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SeekTest {
	private static final int ON = Seek.COUNT + 5;
	private static Seek<String> four() { return new Seek<>(List.of("s", "a", "b", "c"), Set.of("s")); }

	@Test void onlySeekersFindAndNotWhileTheyCount() {
		Seek<String> g = four();
		assertFalse(g.hit("s", "a", Seek.COUNT - 1));
		assertFalse(g.hit("a", "b", ON));
		assertTrue(g.hit("s", "a", ON));
		assertFalse(g.hit("s", "a", ON), "found only once");
		assertTrue(g.hit("a", "b", ON), "who was found seeks too");
		assertEquals(List.of("a", "b"), g.found());
		assertEquals(Set.of("c"), g.hiders());
	}

	@Test void theLastOnesHiddenWinElseTheFirstSeeker() {
		Seek<String> g = four();
		g.hit("s", "a", ON);
		assertEquals(Set.of("b", "c"), g.winners());
		g.hit("a", "b", ON);
		assertFalse(g.over());
		g.reveal("c");
		assertTrue(g.over());
		assertEquals(Set.of("s"), g.winners(), "those who were found do not win for seeking");
	}

	@Test void somebodyTakesOverWhenTheOnlySeekerLeaves() {
		Seek<String> g = four();
		String next = g.left("s", new Random(4));
		assertNotNull(next);
		assertEquals(Set.of(next), g.seekers());
		assertEquals(Set.of(next), g.first());
		assertEquals(2, g.hiders().size());
	}

	@Test void withOneHiderLeftItIsOverInstead() {
		Seek<String> g = new Seek<>(List.of("s", "a"), Set.of("s"));
		assertNull(g.left("s", new Random(4)));
		assertTrue(g.over());
		assertEquals(Set.of("a"), g.winners());
		g = new Seek<>(List.of("s", "a"), Set.of("s"));
		assertNull(g.left("a", new Random(4)));
		assertTrue(g.over());
		assertEquals(Set.of("s"), g.winners());
	}

	@Test void noSecondSeekerIsDrawnWhileOneIsThere() {
		Seek<String> g = four();
		g.hit("s", "a", ON);
		assertNull(g.left("s", new Random(1)));
		assertEquals(Set.of("a"), g.seekers());
		g.reveal("b");
		g.reveal("c");
		assertFalse(g.winners().isEmpty(), "somebody has to win even if the first seeker went home");
	}

	@Test void glowsEveryTwoMinutesInTheSecondHalf() {
		int half = Seek.COUNT + Seek.SEEK / 2, n = 0;
		for (int t = 0; t < Seek.COUNT + Seek.SEEK; t++) {
			if (Seek.glows(t)) { n++; assertTrue(t >= half); assertEquals(0, (t - half) % (120 * 20)); assertTrue(Seek.glowsSoon(t - Seek.WARNING)); }
			int next = Seek.nextGlow(t);
			if (next >= 0) assertTrue(Seek.glows(t + next), "at " + t);
		}
		assertEquals(2, n);
		assertEquals(-1, Seek.nextGlow(Seek.COUNT + Seek.SEEK - 10));
	}
}
