package dev.season.jobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {
	private static Order order(int count, long pay) { return new Order(1, new UUID(0, 1), "minecraft:sand", count, 0, pay); }

	@Test void partsArePaidInPart() {
		Order o = order(640, 500);
		assertEquals(250, o.payFor(320));
		o = o.brought(320);
		assertEquals(320, o.left());
		assertEquals(250, o.rest());
		assertEquals(250, o.payFor(320));
	}

	@Test void noDollarIsMadeOrLostHoweverItIsSplit() {
		Random random = new Random(3);
		for (int i = 0; i < 2000; i++) {
			Order o = order(1 + random.nextInt(Order.MOST), 1 + random.nextLong(1_000_000_000_000L));
			long paid = 0, all = o.pay();
			while (o.left() > 0) {
				int n = 1 + random.nextInt(o.left());
				assertTrue(o.payFor(n) >= 0);
				paid += o.payFor(n);
				o = o.brought(n);
				assertEquals(all, paid + o.rest());
			}
			assertEquals(all, paid);
		}
	}

	@Test void theLargestOrderDoesNotOverflow() {
		Order o = order(Order.MOST, 1_000_000_000_000L);
		assertEquals(1_000_000_000_000L, o.payFor(Order.MOST));
		assertEquals(500_000_000_000L, o.payFor(Order.MOST / 2));
	}

	@Test void nobodyBringsMoreThanWanted() {
		assertThrows(IllegalArgumentException.class, () -> order(10, 10).brought(11));
		assertThrows(IllegalArgumentException.class, () -> order(10, 10).brought(0));
		assertThrows(IllegalArgumentException.class, () -> order(10, 10).brought(-3));
	}
}
