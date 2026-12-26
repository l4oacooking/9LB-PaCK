package dev.season.contests;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.contests.Tally.Score;
import java.util.List;
import org.junit.jupiter.api.Test;

class TallyTest {
	@Test void mostVotesWin() { assertEquals(List.of(1), Tally.winners(3, List.of(1, 0, 1, 2))); }
	@Test void equalVotesShare() { assertEquals(List.of(0, 2), Tally.winners(3, List.of(0, 2, 2, 0, 1))); }
	@Test void noVoteNoWinner() { assertEquals(List.of(), Tally.winners(3, List.of())); }
	@Test void votesForNobodyAreIgnored() {
		assertArrayEquals(new int[] {1, 0}, Tally.count(2, List.of(-1, 7, 0)));
		assertEquals(List.of(), Tally.winners(2, List.of(2, -5)));
	}

	@Test void theAverageCountsNotTheSum() {
		Score few = Score.of(List.of(9, 9)), many = Score.of(List.of(8, 8, 8, 8));
		assertTrue(few.compareTo(many) > 0);
		assertEquals(90, few.tenths());
		assertEquals("9.0", Score.text(few.tenths()));
	}

	@Test void averagesAreComparedExactly() {
		// 7.6666 and 7.6667 look the same on the screen, 23/3 and 46/6 are the same.
		assertEquals(0, new Score(23, 3).compareTo(new Score(46, 6)));
		assertTrue(new Score(23, 3).compareTo(new Score(76, 10)) > 0);
		assertEquals("7.7", Score.text(new Score(23, 3).tenths()));
	}

	@Test void withoutVotesLast() {
		List<Score> s = List.of(new Score(0, 0), new Score(1, 1), new Score(30, 3), new Score(10, 1));
		assertEquals(List.of(2, 3, 1, 0), Tally.ranking(s));
		assertEquals(1, Tally.place(s, 3));
		assertEquals(3, Tally.place(s, 1));
		assertEquals(4, Tally.place(s, 0));
		assertEquals(List.of(2, 3), Tally.best(s));
		assertEquals("-", Score.text(s.getFirst().tenths()));
	}

	@Test void nobodyGotAVote() { assertEquals(List.of(), Tally.best(List.of(new Score(0, 0), new Score(0, 0)))); }

	@Test void thePotIsSharedToTheLastDollar() {
		for (long pot : new long[] {0, 1, 100, 101, 1_000_000_000_007L}) for (int n = 1; n < 6; n++) {
			List<Long> parts = Tally.split(pot, n);
			assertEquals(pot, parts.stream().mapToLong(Long::longValue).sum());
			assertTrue(parts.getFirst() - parts.getLast() <= 1);
		}
		assertEquals(List.of(), Tally.split(50, 0));
	}
}
