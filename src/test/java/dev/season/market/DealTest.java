package dev.season.market;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DealTest {
	private final Deal logs = new Deal(16, 50);

	@Test void sellsWholePacksOnly() {
		assertEquals(3, logs.packs(63));
		assertEquals(4, logs.packs(64));
		assertEquals("Sold out.", logs.buy(1, 15, 1000, 640).problem());
		Deal.Sum s = logs.buy(3, 63, 1000, 640);
		assertNull(s.problem());
		assertEquals(48, s.pieces());
		assertEquals(150, s.total());
	}

	@Test void refusesWhatCannotWork() {
		assertNotNull(logs.buy(0, 64, 1000, 640).problem());
		assertNotNull(logs.buy(-5, 64, 1000, 640).problem());
		assertNotNull(logs.buy(5, 64, 1000, 640).problem(), "only 4 packs are there");
		assertNotNull(logs.buy(Integer.MAX_VALUE, 64, Long.MAX_VALUE, Integer.MAX_VALUE).problem());
		assertEquals("You need $200, you have $199.", logs.buy(4, 64, 199, 640).problem());
		assertEquals("You only have room for 1 pack.", logs.buy(2, 64, 1000, 31).problem());
		assertEquals("You have no room for it in your pockets.", logs.buy(2, 64, 1000, 15).problem());
		assertEquals("The owner has not set a price yet.", Deal.NONE.buy(1, 64, 1000, 640).problem());
	}

	@Test void allMeansWhatTheBuyerCanPayAndCarry() {
		assertEquals(10, logs.most(160, 1000, 640));
		assertEquals(3, logs.most(160, 199, 640));
		assertEquals(2, logs.most(160, 1000, 40));
		assertEquals(0, Deal.NONE.most(160, 1000, 640));
	}

	@Test void theHighestSumDoesNotOverflow() {
		Deal dear = new Deal(1, Deal.MOST);
		assertEquals(1728 * Deal.MOST, dear.buy(1728, 1728, Long.MAX_VALUE, 1728).total());
	}

	@Test void pricesHaveLimits() {
		assertNull(Deal.problem(1, 1, 27, 1));
		assertNull(Deal.problem(1728, Deal.MOST, 27, 64));
		assertNotNull(Deal.problem(0, 5, 27, 64));
		assertNotNull(Deal.problem(1729, 5, 27, 64));
		assertNotNull(Deal.problem(28, 5, 27, 1));
		assertNotNull(Deal.problem(1, 0, 27, 64));
		assertNotNull(Deal.problem(1, -7, 27, 64));
		assertNotNull(Deal.problem(1, Deal.MOST + 1, 27, 64));
	}

	@Test void theStallLooksAsFullAsItIs() {
		assertEquals(0, logs.shown(15, 6));
		assertEquals(1, logs.shown(16, 6));
		assertEquals(6, logs.shown(1728, 6));
	}
}
