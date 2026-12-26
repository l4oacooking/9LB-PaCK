package dev.season.missions;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.missions.Rules.Now;
import dev.season.missions.Rules.Press;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RulesTest {
	@Test void nextOnesComeAfterTwoToFourDays() {
		assertEquals(100 + 2 * Rules.DAY, Rules.next(100, 0));
		assertEquals(100 + 4 * Rules.DAY, Rules.next(100, 1));
	}

	@Test void neverMoreThanOneOrTwo() {
		assertEquals(0, Rules.give(1, 0), "alone there is nobody to fool");
		assertEquals(1, Rules.give(2, 0));
		assertEquals(1, Rules.give(3, 0));
		assertEquals(0, Rules.give(3, 1));
		assertEquals(2, Rules.give(8, 0));
		assertEquals(1, Rules.give(8, 1));
		assertEquals(0, Rules.give(8, 5));
	}

	@Test void waitingLongerHelpsButIsNeverSure() {
		double justHad = Rules.playerWeight(1000, 1000), days = Rules.playerWeight(6 * Rules.DAY, 0), never = Rules.playerWeight(0, -1);
		assertTrue(justHad > 0 && justHad < days && days < never);
		assertEquals(never, Rules.playerWeight(1000 * Rules.DAY, 0), "it stops growing");
	}

	@Test void pickFollowsTheWeights() {
		assertEquals(-1, Rules.pick(new double[0], .5));
		assertEquals(-1, Rules.pick(new double[] { 0, 0 }, .5));
		assertEquals(1, Rules.pick(new double[] { 0, 3, 0 }, 0));
		assertEquals(1, Rules.pick(new double[] { 0, 3, 0 }, 1));
		int[] hits = new int[3];
		Random r = new Random(5);
		for (int i = 0; i < 6000; i++) hits[Rules.pick(new double[] { 1, 2, 3 }, r.nextDouble())]++;
		assertEquals(1000, hits[0], 120);
		assertEquals(2000, hits[1], 150);
		assertEquals(3000, hits[2], 150);
	}

	@Test void sameMissionHardlyComesTwice() { assertTrue(Rules.kindWeight(-1) > 20 * Rules.kindWeight(0)); }

	@Test void anglesAreRight() {
		assertEquals(0, Rules.angle(0, 0, 1, 0, 0, 5), 1e-6);
		assertEquals(90, Rules.angle(0, 0, 1, 3, 0, 0), 1e-6);
		assertEquals(180, Rules.angle(0, 0, 1, 0, 0, -.1), 1e-6);
		assertEquals(0, Rules.angle(0, 0, 0, 1, 1, 1), 1e-6, "no direction at all must not give NaN");
	}

	@Test void behindIsBehind() {
		assertTrue(Rules.behind(0, 1, 0, -3));
		assertTrue(Rules.behind(0, 1, 1, -3));
		assertFalse(Rules.behind(0, 1, 3, 0), "beside is not behind");
		assertFalse(Rules.behind(0, 1, 0, 3));
		assertFalse(Rules.behind(0, 0, 0, 3), "somebody who looks straight down has no front");
	}

	@Test void progressCountsWaitsAndBreaks() {
		assertEquals(15, Rules.progress(10, Now.YES, 5, 60));
		assertEquals(60, Rules.progress(58, Now.YES, 5, 60));
		assertEquals(10, Rules.progress(10, Now.WAIT, 5, 60));
		assertEquals(0, Rules.progress(10, Now.BROKEN, 5, 60));
	}

	@Test void keyRestsCatchesOrCosts() {
		assertEquals(Press.RESTING, Rules.press(1, true, 2, true), "a resting key must not say anything about the other one");
		assertEquals(Press.CAUGHT, Rules.press(0, true, 5, false));
		assertEquals(Press.CAUGHT, Rules.press(0, true, 40, true));
		assertEquals(Press.WRONG, Rules.press(0, true, 40, false));
		assertEquals(Press.WRONG, Rules.press(0, false, 5, true));
	}

	@Test void aSecondPressBelongsToTheSameMoment() {
		assertTrue(Rules.justNow(100, 100) && Rules.justNow(100, 100 + Rules.TWICE - 1));
		assertFalse(Rules.justNow(100, 100 + Rules.TWICE));
		assertFalse(Rules.justNow(-Rules.TWICE, 0), "nobody was ever caught");
	}

	@Test void moneyIsHalfAndTheFineNeverTooHigh() {
		assertEquals(400, Rules.caughtPay(800));
		assertEquals(50, Rules.fine(1000));
		assertEquals(20, Rules.fine(20));
		assertEquals(0, Rules.fine(0));
	}
}
