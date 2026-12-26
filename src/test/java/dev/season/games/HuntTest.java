package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HuntTest {
	private static Hunt<String> six() { return new Hunt<>(List.of("a", "b", "c", "d", "e", "f"), Set.of("a", "b")); }

	@Test void nobodyIsHurtInTheHeadStartAndFriendsNever() {
		Hunt<String> h = six();
		assertFalse(h.mayHurt("c", "a", Hunt.HEAD_START - 1));
		assertTrue(h.mayHurt("c", "a", Hunt.HEAD_START));
		assertTrue(h.mayHurt("a", "c", Hunt.HEAD_START));
		assertFalse(h.mayHurt("c", "d", Hunt.HEAD_START));
		assertFalse(h.mayHurt("a", "b", Hunt.HEAD_START));
		h.gone("a");
		assertFalse(h.mayHurt("c", "a", Hunt.HEAD_START), "a caught runner is out of it");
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
