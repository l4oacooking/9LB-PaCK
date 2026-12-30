package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HuntTest {
	private static Hunt<String> six() { return new Hunt<>(List.of("a", "b", "c", "d", "e", "f"), Set.of("a", "b")); }

	@Test void friendsAreNeverHurt() {
		Hunt<String> h = six();
		assertTrue(h.mayHurt("c", "a"));
		assertTrue(h.mayHurt("a", "c"));
		assertFalse(h.mayHurt("c", "d"));
		assertFalse(h.mayHurt("a", "b"));
		h.gone("a");
		assertFalse(h.mayHurt("c", "a"), "a caught runner is out of it");
	}

	@Test void theWayToTheRunnerDoesNotCount() {
		assertEquals(12 * 60 * 20, Hunt.ends(0));
		assertEquals(Hunt.HUNT + 1000, Hunt.ends(215), 1, "50 seconds for 215 blocks");
		assertEquals(18 * 60 * 20, Hunt.ends(5000), "never more than 18 minutes");
	}

	@Test void huntersWinWhenTheLastRunnerIsCaught() {
		Hunt<String> h = six();
		h.gone("a");
		assertFalse(h.over());
		h.gone("b");
		assertTrue(h.over());
		assertEquals(Set.of("c", "d", "e", "f"), h.winners());
	}

	@Test void onlyTheRunnersWhoLiveWinWhenTimeIsUp() {
		Hunt<String> h = six();
		h.gone("a");
		assertEquals(Set.of("b"), h.winnersWhenTimeIsUp());
	}

	@Test void withoutHuntersTheRunnersWin() {
		Hunt<String> h = new Hunt<>(List.of("a", "b"), Set.of("a"));
		assertFalse(h.over());
		h.gone("b");
		assertTrue(h.over());
		assertEquals(Set.of("a"), h.winners());
	}
}
