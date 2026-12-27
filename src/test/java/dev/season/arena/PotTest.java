package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PotTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

	@Test void theWinnerGetsTheCostAndTheFees() {
		Pot p = Pot.EMPTY.cost(A, 1000).fee(A, 50).fee(B, 50).fee(C, 50);
		assertEquals(1150, p.all());
		assertEquals(Map.of(A, 1050L, B, 50L, C, 50L), p.back());
	}

	@Test void whoLeavesGetsTheFeeButNotTheCost() {
		Pot p = Pot.EMPTY.cost(A, 1000).fee(A, 50).fee(B, 50).withoutFee(A);
		assertEquals(1050, p.all());
		assertEquals(Map.of(A, 1000L, B, 50L), p.back());
		assertEquals(p, p.withoutFee(A), "a second time changes nothing");
	}

	@Test void nothingPaidIsAnEmptyPot() {
		assertTrue(Pot.EMPTY.cost(A, 0).fee(B, 0).fee(C, -5).isEmpty());
		assertEquals(Map.of(), Pot.EMPTY.back());
		assertEquals(0, Pot.EMPTY.all());
	}

	@Test void doesNotChangeByWhatOthersDoWithTheirMap() {
		Map<UUID, Long> mine = new HashMap<>(Map.of(A, 5L));
		Pot p = new Pot(mine, Map.of());
		mine.put(B, 100L);
		assertEquals(5, p.all());
	}

	/** Whatever happens in which order: what people have and what is in the pot is always the same together. */
	@Test void noMoneyAppearsOrVanishes() {
		Random random = new Random(7);
		UUID[] who = { A, B, C };
		for (int round = 0; round < 500; round++) {
			Map<UUID, Long> have = new HashMap<>();
			for (UUID u : who) have.put(u, 5000L);
			Pot pot = Pot.EMPTY;
			for (int i = 0; i < 12; i++) {
				UUID u = who[random.nextInt(3)];
				long money = random.nextInt(300);
				switch (random.nextInt(4)) {
					case 0 -> { have.merge(u, -money, Long::sum); pot = pot.fee(u, money); }
					case 1 -> { have.merge(u, -money, Long::sum); pot = pot.cost(u, money); }
					case 2 -> { have.merge(u, pot.fees().getOrDefault(u, 0L), Long::sum); pot = pot.withoutFee(u); }
					default -> {
						Pot was = pot;
						pot = Pot.EMPTY;
						was.back().forEach((x, m) -> have.merge(x, m, Long::sum));
						for (UUID x : who) assertEquals(5000, have.get(x));
					}
				}
				assertEquals(15_000, have.values().stream().mapToLong(Long::longValue).sum() + pot.all());
			}
		}
	}
}
