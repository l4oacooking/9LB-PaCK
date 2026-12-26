package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.api.Clock;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class WishTest {
	private static final long DAY = Clock.DAY;
	private final PriceTable table = PriceTable.load();

	@Test void oneEveryThreeDaysForOneDay() {
		assertFalse(Wish.due(List.of(), DAY - 1));
		assertTrue(Wish.due(List.of(), DAY));
		List<Wish> w = Wish.next(List.of(), table, DAY, new Random(1)::nextInt);
		assertTrue(w.getLast().at(DAY) && w.getLast().at(2 * DAY - 1));
		assertFalse(w.getLast().at(2 * DAY));
		assertFalse(Wish.due(w, 4 * DAY - 1));
		assertTrue(Wish.due(w, 4 * DAY));
	}

	@Test void neverTheSameAgainSoonAndNothingRareOrFarAway() {
		Random r = new Random(8);
		List<Wish> w = List.of();
		for (int i = 0; i < 400; i++) {
			List<Wish> before = w;
			w = Wish.next(w, table, i * 3 * DAY, r::nextInt);
			String now = w.getLast().thing();
			assertTrue(before.stream().noneMatch(p -> p.thing().equals(now)));
			assertFalse(table.thing(now).rare() || table.thing(now).far(), now);
			assertTrue(w.size() <= 12);
		}
	}
}
