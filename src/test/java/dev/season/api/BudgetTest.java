package dev.season.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BudgetTest {
	@Test void aFloodStopsAndComesBackSlowly() {
		Budget b = new Budget(100);
		int heard = 0;
		for (int i = 0; i < 5000; i++) if (b.take(1, 100)) heard++;
		assertEquals(60, heard);
		assertFalse(b.take(1, 100));
		assertTrue(b.take(1, 101));
		assertFalse(b.take(1, 101));
		for (int i = 0; i < 5000; i++) b.take(1, 101 + i / 250);
		assertFalse(b.take(10, 120));
		assertTrue(b.take(10, 140));
	}

	@Test void aLongPauseGivesNoMoreThanTheMost() {
		Budget b = new Budget(0);
		int heard = 0;
		for (int i = 0; i < 500; i++) if (b.take(1, Integer.MAX_VALUE)) heard++;
		assertEquals(60, heard);
	}

	@Test void theNextWorldStartsAgain() {
		Budget b = new Budget(50_000);
		while (b.take(1, 50_000)) { }
		assertTrue(b.take(10, 3));
	}
}
