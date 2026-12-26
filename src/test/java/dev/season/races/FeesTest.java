package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FeesTest {
	private static final UUID BUILDER = new UUID(0, 9), A = new UUID(0, 1), B = new UUID(0, 2);

	private static long sum(Map<UUID, Long> m) { return m.values().stream().mapToLong(Long::longValue).sum(); }

	@Test void theBuilderGetsAFifth() { assertEquals(new Fees.Shares(40, 160), Fees.of(Map.of(A, 100L, B, 100L), BUILDER)); }

	@Test void theBuilderPaysTooButEarnsNothingFromThemselves() { assertEquals(new Fees.Shares(20, 180), Fees.of(Map.of(A, 100L, BUILDER, 100L), BUILDER)); }

	@Test void aBuilderAloneGetsEverythingIntoThePot() { assertEquals(new Fees.Shares(0, 100), Fees.of(Map.of(BUILDER, 100L), BUILDER)); }

	@Test void nothingIsNothing() {
		assertEquals(new Fees.Shares(0, 0), Fees.of(Map.of(), BUILDER));
		assertTrue(Fees.rest(Map.of(A, 0L), BUILDER).isEmpty());
	}

	/** Not a dollar may appear or get lost, whatever the sums are. */
	@Test void alwaysAddsUp() {
		Random r = new Random(4);
		for (int i = 0; i < 2000; i++) {
			Map<UUID, Long> paid = new LinkedHashMap<>();
			for (int n = r.nextInt(8) + 1; n > 0; n--) paid.put(r.nextInt(6) == 0 ? BUILDER : new UUID(1, r.nextInt(50)), (long) r.nextInt(1 + r.nextInt(5000)));
			Fees.Shares s = Fees.of(paid, BUILDER);
			Map<UUID, Long> rest = Fees.rest(paid, BUILDER);
			assertEquals(sum(paid), s.builder() + s.pot());
			assertEquals(s.pot(), sum(rest), "what is written down for the jackpot is what is in it");
			rest.forEach((who, left) -> assertTrue(left > 0 && left <= paid.get(who)));
			assertEquals(paid.getOrDefault(BUILDER, 0L), rest.getOrDefault(BUILDER, 0L), "nothing is taken from the builder's own fee");
		}
	}
}
