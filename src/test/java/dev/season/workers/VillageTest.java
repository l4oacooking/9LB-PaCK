package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class VillageTest {
	@Test void threeToFiveByTheSizeOfTheVillage() {
		int before = 0;
		for (int houses = 0; houses < 60; houses++) {
			int n = Village.size(houses);
			assertTrue(n >= 3 && n <= 5 && n >= before, houses + " houses, " + n + " people");
			before = n;
		}
		assertEquals(3, Village.size(0));
		assertEquals(4, Village.size(12));
		assertEquals(5, Village.size(25));
	}

	@Test void everybodyDoesSomethingElse() {
		for (int seed = 0; seed < 200; seed++) {
			List<Trade> all = Village.trades(List.of(), Village.MOST, new Random(seed));
			assertEquals(Village.MOST, all.size());
			assertEquals(all.size(), new HashSet<>(all).size(), "seed " + seed);
		}
	}

	@Test void whatIsMissingComesFirst() {
		for (int seed = 0; seed < 200; seed++) {
			List<Trade> more = Village.trades(List.of(Trade.SHEPHERD, Trade.SHEPHERD), Trade.values().length - 1, new Random(seed));
			assertFalse(more.contains(Trade.SHEPHERD), "there are two already");
			assertEquals(Trade.values().length - 1, new HashSet<>(more).size());
		}
	}

	@Test void nobodyMissingNobodyComes() { assertTrue(Village.trades(List.of(Trade.MINER), 0, new Random(1)).isEmpty()); }
}
