package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class LastTest {
	@Test void itGoesOnUntilOneIsLeft() {
		Last<String> l = new Last<>(List.of("a", "b", "c"));
		assertEquals(List.of(), l.fell(List.of("b")));
		assertEquals(List.of(), l.fell(List.of("b")), "nobody falls twice");
		assertEquals(List.of("c"), l.fell(List.of("a")));
	}

	@Test void theLastOnesWhoFallTogetherShareIt() {
		Last<String> l = new Last<>(List.of("a", "b", "c"));
		l.fell(List.of("a"));
		assertEquals(List.of("b", "c"), l.fell(List.of("b", "c")), "and not a, who was out before");
	}

	@Test void whoeverIsLeftWinsWhenTheOthersGoTogether() { assertEquals(List.of("a"), new Last<>(List.of("a", "b", "c")).fell(List.of("b", "c"))); }
}
