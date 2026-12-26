package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BonusTest {
	/** Plays again and again and returns everything that was paid. */
	private static long play(long[] at, int[] waves) {
		Bonus b = null;
		long all = 0;
		for (int i = 0; i < at.length; i++) { long worth = Waves.bonus(waves[i]); all += Bonus.due(b, worth, at[i]); b = Bonus.after(b, worth, at[i]); }
		return all;
	}

	@Test void onlyTheBestTryCountsWithinTwoDays() {
		assertEquals(Waves.bonus(4), play(new long[] {100, 200, 300}, new int[] {4, 4, 2}), "no money for the same again");
		assertEquals(Waves.bonus(9), play(new long[] {100, 200, 300}, new int[] {2, 6, 9}), "but for more waves than before");
	}

	@Test void afterTwoDaysItBeginsAgain() {
		assertEquals(Waves.bonus(5) * 2, play(new long[] {100, 100 + Bonus.WINDOW}, new int[] {5, 5}));
		assertEquals(Waves.bonus(5), play(new long[] {100, 99 + Bonus.WINDOW}, new int[] {5, 5}));
		assertEquals(Waves.bonus(5) * 2, play(new long[] {100, 60 + Bonus.WINDOW, 100 + Bonus.WINDOW}, new int[] {5, 1, 5}), "a small try in between does not make it longer");
	}

	@Test void nothingIsPaidForNothing() { assertEquals(0, Bonus.due(null, 0, 50)); }
}
