package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SquaresTest {
	private static final Random RANDOM = new Random(1);
	private static final int[] MIXED = { 0, 1, 3, 4, 5, 7, 8, 9, 11, 14, 15, 17, 18, 21, 22, 6, 12, 2, 10, 13, 16, 19, 20, 23, 24 };

	private static void take(Squares<String> s, String who, int time, int... squares) { for (int i : squares) assertEquals(List.of(who), s.take(i, List.of(who), time, RANDOM), who + " gets " + i); }

	@Test void eachOfTheTwelveLinesWinsAndFourDoNot() {
		for (int line : BingoCard.LINES) {
			Squares<String> s = new Squares<>(List.of("a", "b"), false);
			int left = 5;
			for (int i = 0; i < 25; i++) if ((line >> i & 1) != 0) {
				assertEquals(List.of(), s.winners());
				assertEquals(left == 1, s.oneAway("a"), left + " are missing");
				take(s, "a", i, i);
				assertEquals(5 - --left, s.longest("a"));
			}
			assertEquals(List.of("a"), s.winners());
			assertEquals(0, s.longest("b"));
		}
	}

	@Test void manySquaresWithoutALineDoNotWin() {
		Squares<String> s = new Squares<>(List.of("a", "b"), false);
		take(s, "a", 1, 0, 1, 3, 4, 5, 7, 8, 9, 11, 14, 15, 17, 18, 21, 22);
		assertEquals(15, s.count("a"));
		assertEquals(List.of(), s.winners());
	}

	@Test void inBingoASquareStaysOpenForTheOthers() {
		Squares<String> s = new Squares<>(List.of("a", "b", "c"), false);
		take(s, "a", 1, 7);
		assertTrue(s.open("b", 7));
		assertFalse(s.open("a", 7), "nobody gets one twice");
		assertEquals(List.of(), s.take(7, List.of("a"), 2, RANDOM));
		assertEquals(List.of("b", "c"), s.take(7, List.of("a", "b", "c"), 2, RANDOM));
		assertEquals(0b111, List.of("a", "b", "c").stream().mapToInt(x -> s.has(x, 7) ? 1 << x.charAt(0) - 'a' : 0).sum());
	}

	@Test void twoLinesInTheSameMomentWinTogether() {
		Squares<String> s = new Squares<>(List.of("a", "b", "c"), false);
		take(s, "a", 1, 0, 1, 2, 3);
		take(s, "b", 2, 20, 21, 22, 23);
		s.take(4, List.of("a"), 9, RANDOM);
		s.take(24, List.of("b"), 9, RANDOM);
		assertEquals(Set.of("a", "b"), Set.copyOf(s.winners()));
	}

	@Test void inLockoutASquareIsClosedAndALineIsNothing() {
		Squares<String> s = new Squares<>(List.of("a", "b"), true);
		take(s, "a", 1, 0, 1, 2, 3, 4);
		assertEquals(List.of(), s.winners(), "a line does not win");
		assertFalse(s.open("b", 2));
		assertEquals(List.of(), s.take(2, List.of("b"), 5, RANDOM));
		assertEquals(0, s.count("b"));
	}

	@Test void whoeverHasFewerGetsASquareThatTwoWantInTheSameMoment() {
		Squares<String> s = new Squares<>(List.of("a", "b"), true);
		take(s, "a", 1, 0);
		assertEquals(List.of("b"), s.take(1, List.of("a", "b"), 5, RANDOM));
		Set<String> got = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			List<String> one = new Squares<>(List.of("a", "b"), true).take(3, List.of("a", "b"), 5, RANDOM);
			assertEquals(1, one.size(), "only one of them");
			got.addAll(one);
		}
		assertEquals(Set.of("a", "b"), got, "with the same number it is chance, and not whoever joined first");
	}

	@Test void withTwoLockoutEndsAtThirteen() {
		Squares<String> s = new Squares<>(List.of("a", "b"), true);
		for (int i = 0; i < 12; i++) take(s, "a", i, MIXED[i]);
		assertEquals(List.of(), s.winners());
		assertTrue(s.oneAway("a"));
		assertFalse(s.oneAway("b"));
		take(s, "b", 20, MIXED[12], MIXED[13]);
		assertEquals(List.of(), s.winners());
		take(s, "a", 21, MIXED[14]);
		assertEquals(List.of("a"), s.winners());
	}

	@Test void withThreeItEndsAsSoonAsNobodyCanCatchUp() {
		Squares<String> s = new Squares<>(List.of("a", "b", "c"), true);
		for (int i = 0; i < 9; i++) take(s, "a", i, MIXED[i]);
		for (int i = 9; i < 16; i++) take(s, "b", 100 + i, MIXED[i]);
		for (int i = 16; i < 22; i++) take(s, "c", 200 + i, MIXED[i]);
		// 9, 7, 6 and three are open: b could still have 10.
		assertEquals(List.of(), s.winners());
		take(s, "c", 300, MIXED[22]);
		// 9, 7, 7 and two are open: they could have 9 as well, but later.
		assertEquals(List.of("a"), s.winners());
	}

	/** Whole games by chance: it ends in the very moment in which it is certain, not before and not after. */
	@Test void lockoutEndsNeitherTooEarlyNorTooLate() {
		for (int seed = 0; seed < 5000; seed++) {
			Random random = new Random(seed);
			List<String> all = List.of("a", "b", "c", "d", "e").subList(0, 2 + seed % 4);
			Squares<String> s = new Squares<>(all, true);
			List<Integer> order = new ArrayList<>();
			for (int i = 0; i < 25; i++) order.add(i);
			java.util.Collections.shuffle(order, random);
			// Some are better than others.
			int good = random.nextInt(4);
			for (int n = 0; ; n++) {
				List<String> won = s.winners();
				String top = s.standings().getFirst();
				int open = 25 - n;
				boolean caught = all.stream().filter(p -> !p.equals(top)).anyMatch(p -> s.count(p) + open > s.count(top));
				assertEquals(caught ? List.of() : List.of(top), won, "seed " + seed + " after " + n);
				if (!won.isEmpty()) break;
				assertTrue(n < 25, "somebody has to win");
				take(s, random.nextInt(4) < good ? all.getFirst() : all.get(random.nextInt(all.size())), n * 10, order.get(n));
			}
		}
	}

	@Test void whenTimeIsUpMostSquaresWinAndThenTheEarliest() {
		for (boolean lockout : new boolean[] { false, true }) {
			Squares<String> s = new Squares<>(List.of("a", "b", "c"), lockout);
			assertEquals(List.of(), s.best(), "nobody has anything");
			take(s, "a", 10, 0, 1);
			take(s, "b", 20, 7, 8);
			take(s, "c", 5, 14);
			assertEquals(List.of("a"), s.best());
			take(s, "c", 30, 16);
			assertEquals(List.of("a"), s.best(), "the others were later");
			take(s, "b", 40, 22);
			assertEquals(List.of("b"), s.best());
			assertEquals(List.of("b", "a", "c"), s.standings());
		}
	}

	@Test void whatSomebodyHadIsOpenAgainWhenTheyLeave() {
		Squares<String> s = new Squares<>(List.of("a", "b", "c"), true);
		for (int i = 0; i < 9; i++) take(s, "a", i, MIXED[i]);
		s.left("a");
		assertEquals(List.of("b", "c"), s.standings());
		assertEquals(List.of(), s.winners(), "nobody has won by that");
		take(s, "b", 50, MIXED[0]);
		assertEquals(0, s.count("a"));
	}
}
