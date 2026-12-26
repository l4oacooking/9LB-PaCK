package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RichesTest {
	@Test void steps() {
		long[][] all = {{0, 0}, {99, 0}, {100, 100}, {199, 100}, {200, 200}, {499, 200}, {500, 500}, {999, 500}, {1000, 1000}, {4999, 2000}, {9999, 5000}, {10_000, 10_000}, {1_000_000_000_000L, 1_000_000_000_000L}};
		for (long[] a : all) assertEquals(a[1], Riches.step(a[0]), "of " + a[0]);
	}

	@Test void theSmallestBountyDoesNotShow() { assertEquals(Riches.step(7_400), Riches.step(7_200)); }

	@Test void neverMoreThanThereIsAndNeverFallingWhenItRises() {
		long before = 0;
		for (long w = 0; w < 300_000; w += 7) {
			long s = Riches.step(w);
			assertTrue(s <= w && s >= before && (s == 0 ? w < 100 : w < s * 5 / 2 + 1), "" + w);
			before = s;
		}
	}
}
