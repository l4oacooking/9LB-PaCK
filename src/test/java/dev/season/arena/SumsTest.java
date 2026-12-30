package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class SumsTest {
	/** What the bank adds if so many players stay to the end of a long match. */
	private static long bank(int players, long lastPaid, long now) { return Prizes.bank(Collections.nCopies(players, 5 * 60 * 20), lastPaid, now); }

	@Test void bankPaysOncePerTwoDays() {
		assertEquals(400, bank(4, Prizes.NEVER, 0));
		assertEquals(0, bank(4, 1000, 1000));
		assertEquals(0, bank(4, 1000, 1000 + 2 * 24000 - 1));
		assertEquals(300, bank(3, 1000, 1000 + 2 * 24000));
		assertEquals(24000, Prizes.pause(0, 24000));
	}

	@Test void bankPaysForTheTimeSomebodyPlays() {
		assertEquals(0, Prizes.bank(List.of(1, 0), Prizes.NEVER, 0), "gave up at once");
		assertEquals(100, Prizes.bank(List.of(3 * 60 * 20, 1), Prizes.NEVER, 0), "one of them gave up at once");
		assertEquals(100, Prizes.bank(List.of(90 * 20, 90 * 20), Prizes.NEVER, 0), "half of the time, half of the money");
		assertEquals(200, Prizes.bank(List.of(3 * 60 * 20, 12 * 60 * 20), Prizes.NEVER, 0), "never more than all of it");
	}

	/** However somebody cuts it up, one kind of game brings one player no more than $100 for every two game days. */
	@Test void manyShortMatchesAreNotWorthMore() {
		for (int ticks : new int[] { 1, 20, 200, 1000, 90 * 20, 3 * 60 * 20, 5000 }) {
			long now = 0, last = Prizes.NEVER, got = 0;
			while (now < 5 * Prizes.EVERY) {
				now += ticks;
				long money = Prizes.bank(List.of(ticks), last, now);
				if (money > 0) { got += money; last = Prizes.paidAt(ticks, now); }
				// The first money of a pause comes at its beginning.
				assertTrue(got <= 100.0 * now / Prizes.EVERY + Prizes.bank(List.of(ticks), Prizes.NEVER, now), ticks + " ticks at " + now + ": $" + got);
			}
		}
		assertEquals(Prizes.EVERY / 2, Prizes.pause(Prizes.paidAt(90 * 20, 5000), 5000), "half of the pause, also in the first days");
		assertEquals(Prizes.EVERY, Prizes.pause(Prizes.paidAt(12 * 60 * 20, 5000), 5000));
	}

	@Test void sharingLosesNothing() {
		for (long pot : new long[] { 0, 1, 99, 100, 1001, 123456789 }) for (int n = 1; n < 9; n++) {
			long all = 0;
			for (long s : Prizes.shares(pot, n)) { all += s; assertTrue(s >= pot / n && s <= pot / n + 1); }
			assertEquals(pot, all);
		}
		assertTrue(Prizes.shares(100, 0).isEmpty());
	}

	@Test void borderAlwaysGetsSmaller() {
		Shrink s = new Shrink(1200, 9600, 104, 6, 5);
		assertEquals(5, s.steps().size());
		double r = 104;
		int free = 1200;
		for (Shrink.Step step : s.steps()) {
			assertTrue(step.radius() < r);
			assertTrue(step.at() >= free, "steps do not overlap");
			// Nobody should be pushed faster than they can walk (4.3 blocks per second).
			assertTrue((r - step.radius()) / (step.ticks() / 20.0) < 2.5, "a walk away");
			r = step.radius();
			free = step.end();
		}
		assertEquals(6, r, 1e-9);
		assertEquals(9600, free);
		assertNull(s.at(0));
		assertNotNull(s.at(s.steps().get(2).at()));
		assertEquals(s.steps().get(0).at() - 100, s.until(100));
		assertEquals(0, s.until(s.steps().get(0).at()));
		assertEquals(-1, s.until(9600));
	}

	/** Last one alive starts wherever people are, so its border can be very wide, and still everybody can walk ahead of it. */
	@Test void aWideBorderIsNeverFasterThanPeopleWalk() {
		for (double wide : new double[] { 150, 400, 1040, 1500 }) {
			Shrink s = Shrink.walked(1800, 12000, wide, 8, 5, 3, 900);
			double r = wide;
			int free = 1800;
			for (Shrink.Step step : s.steps()) {
				assertTrue(step.at() >= free, wide + ": steps do not overlap");
				assertTrue((r - step.radius()) / (step.ticks() / 20.0) <= 3.001, wide + ": " + r + " to " + step.radius() + " in " + step.ticks());
				r = step.radius();
				free = step.end();
			}
			assertEquals(5, s.steps().size());
			assertEquals(8, r, 1e-9);
			assertEquals(free, s.end());
			assertTrue(s.end() >= 12000 - 20 && s.end() <= 15 * 60 * 20, wide + " ends after " + s.end() / 1200.0 + " minutes");
		}
	}

	@Test void theMiddleIsWhereMostPeopleAre() {
		assertEquals(0, Spots.median(List.of()));
		assertEquals(7, Spots.median(List.of(7.0)));
		assertEquals(5, Spots.median(List.of(4.0, 6.0)));
		assertEquals(20, Spots.median(List.of(9000.0, 10.0, 20.0)), "one who is far away does not move it");
	}

	@Test void ringLooksInwards() {
		for (int of = 1; of < 12; of++) for (int n = 0; n < of; n++) {
			double[] p = Spots.ring(n, of, 10);
			assertEquals(10, Math.hypot(p[0], p[1]), 1e-9);
			// Minecraft looks along (-sin yaw, cos yaw).
			double yaw = Math.toRadians(Spots.inwards(p[0], p[1]));
			assertEquals(0, p[0] - Math.sin(yaw) * 10, 1e-4);
			assertEquals(0, p[1] + Math.cos(yaw) * 10, 1e-4);
		}
	}

	@Test void nobodyJumpsOverTheBorder() {
		assertTrue(Spots.jumped(0, 0, 9, 0, -5, -5, 5, 5), "a pearl");
		assertTrue(Spots.jumped(4.9, 4.9, 4.9, -8.2, -5, -5, 5, 5));
		assertFalse(Spots.jumped(4.9, 0, 5.2, 0, -5, -5, 5, 5), "pushed a little by the border or by somebody");
		assertFalse(Spots.jumped(-4, 0, 4, 0, -5, -5, 5, 5), "a pearl that stays inside");
		assertFalse(Spots.jumped(6, 0, 12, 0, -5, -5, 5, 5), "the border has overtaken them, and it hurts them already");
		assertFalse(Spots.jumped(12, 0, 0, 0, -5, -5, 5, 5), "back in");
	}

	@Test void startsBesideAHouseAndNotOnIt() {
		assertTrue(Spots.detour(5, 0) < Spots.detour(0, 4), "five steps to the street are better than the roof");
		assertTrue(Spots.detour(5, 0) < Spots.detour(0, -4), "and better than the cellar");
		assertEquals(Spots.detour(3, 0), Spots.detour(3, 1), "a step does not matter");
		assertTrue(Spots.detour(0, 3) < Spots.detour(20, 0), "a hill is all right if everything else is far away");
	}

	/** One letter per block from the top: _ free, # solid, ~ water, T tree. Returns how many blocks from the bottom, -1 = nowhere. */
	private static int ground(String fromTop) {
		int top = fromTop.length() - 1;
		return Spots.ground(top, 0, y -> switch (fromTop.charAt(top - y)) { case '#' -> Spots.Kind.SOLID; case '~' -> Spots.Kind.LIQUID; case 'T' -> Spots.Kind.TREE; default -> Spots.Kind.FREE; });
	}

	@Test void groundIsWhereOneCanStand() {
		assertEquals(2, ground("____###"));
		assertEquals(0, ground("_T_TT___#"), "below the tree");
		assertEquals(3, ground("___T__T"), "only leaves: on top of them");
		assertEquals(1, ground("___~#"), "not under water");
		assertEquals(-1, ground("_______"));
		assertEquals(2, ground("___T##"), "a trunk with ground right below cannot be entered, so the tree it is");
		assertEquals(4, ground("_#__##"), "a roof counts, it is the highest");
	}
}
