package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RolesTest {
	@Test void someoneIsAlwaysLeftForTheOtherSide() {
		for (int n = 2; n <= 12; n++) {
			List<Integer> all = java.util.stream.IntStream.range(0, n).boxed().toList();
			for (int seed = 0; seed < 50; seed++) {
				assertEquals(Roles.runners(n), Roles.draw(all, Roles.runners(n), Set.of(), new Random(seed)).size());
				assertTrue(Roles.draw(all, 99, Set.of(), new Random(seed)).size() == n - 1);
			}
			assertTrue(Roles.seekers(n) < n);
		}
		assertEquals(1, Roles.runners(5));
		assertEquals(2, Roles.runners(6));
	}

	@Test void everybodyGetsATurn() {
		List<String> all = List.of("a", "b", "c");
		Random random = new Random(1);
		Set<String> last = Set.of(), seen = new HashSet<>();
		for (int i = 0; i < 40; i++) {
			Set<String> now = Roles.draw(all, 1, last, random);
			assertNotEquals(last, now, "twice in a row");
			last = now;
			seen.addAll(now);
		}
		assertEquals(Set.copyOf(all), seen);
	}

	@Test void twoPlayersWhoBothHadItStillPlay() { assertEquals(1, Roles.draw(List.of("a", "b"), 1, Set.of("a", "b"), new Random(3)).size()); }
}
