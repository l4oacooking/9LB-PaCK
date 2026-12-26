package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class HaggleTest {
	private static final int LOWEST = 780;
	private static Haggle fresh(int patience) { return Haggle.fresh(patience, LOWEST, 0, 0); }

	@Test void neverBelowTheirLowestAndNeverUpWhileTheyArePatient() {
		for (int seed = 0; seed < 500; seed++) {
			Random r = new Random(seed);
			Haggle h = fresh(30);
			while (h.patience() >= 2 && !h.over()) {
				Haggle next = h.push(Haggle.Move.of(r.nextInt(3)), 0, r, 5).next();
				assertTrue(next.share() <= h.share(), "went up without being angry");
				assertTrue(next.share() >= LOWEST, "below the lowest: " + next.share());
				assertTrue(next.patience() < h.patience());
				h = next;
			}
		}
	}

	@Test void pushingUsuallyHelps() {
		int cheaper = 0;
		for (int seed = 0; seed < 1000; seed++) if (fresh(4).push(Haggle.Move.LESS, 0, new Random(seed * 7919L), 0).next().share() < 1000) cheaper++;
		assertTrue(cheaper > 650 && cheaper < 900, "" + cheaper);
	}

	@Test void tooMuchMakesItDearerAndThenTheyAreDone() {
		for (int seed = 0; seed < 200; seed++) {
			Random r = new Random(seed);
			Haggle h = fresh(2);
			h = h.push(Haggle.Move.LESS, 0, r, 0).next();
			h = h.push(Haggle.Move.LESS, 0, r, 0).next();
			Haggle.Answer angry = h.push(Haggle.Move.LESS, 0, r, 0);
			assertEquals(Haggle.Reply.ANGRY, angry.reply());
			assertEquals(Mood.ANGRY, angry.next().mood());
			assertTrue(angry.next().share() >= 1150 && angry.next().share() < 1300, "" + angry.next().share());
			assertEquals(Haggle.Reply.DONE, angry.next().push(Haggle.Move.LESS, 0, r, 0).reply());
		}
	}

	/** However it goes, it ends: with a last word or with a door slammed. */
	@Test void everyHaggleEnds() {
		for (int seed = 0; seed < 2000; seed++) {
			Random r = new Random(seed);
			int patience = 3 + r.nextInt(4), pushes = 0;
			Haggle h = fresh(patience);
			for (Haggle.Reply reply = null; !h.over() && reply != Haggle.Reply.DONE; pushes++) { Haggle.Answer a = h.push(Haggle.Move.of(r.nextInt(3)), 0, r, 0); h = a.next(); reply = a.reply(); }
			assertTrue(pushes <= patience + 2, pushes + " pushes with a patience of " + patience);
			assertTrue(h.share() < 1300, "never dearer than a third more");
		}
	}

	@Test void halfCostsTwoOfTheirPatience() {
		assertEquals(3, fresh(5).push(Haggle.Move.HALF, 0, new Random(1), 0).next().patience());
		assertEquals(Haggle.Reply.ANGRY, fresh(1).push(Haggle.Move.HALF, 0, new Random(1), 0).reply());
	}

	@Test void theFloorOfTheJobHolds() {
		for (int seed = 0; seed < 300; seed++) {
			Random r = new Random(seed);
			Haggle h = fresh(6);
			for (int i = 0; i < 6 && !h.over(); i++) h = h.push(Haggle.Move.LESS, 950, r, 0).next();
			assertTrue(h.share() >= 950, "" + h.share());
		}
		assertEquals(Haggle.Reply.FLOOR, fresh(6).push(Haggle.Move.LESS, 1000, new Random(3), 0).reply());
	}

	@Test void theLastOfferEndsIt() {
		Haggle h = fresh(5).push(Haggle.Move.LAST, 0, new Random(2), 0).next();
		assertTrue(h.over());
		Haggle.Answer again = h.push(Haggle.Move.LESS, 0, new Random(2), 0);
		assertEquals(Haggle.Reply.LAST_NO, again.reply());
		assertEquals(h, again.next());
	}

	@Test void goodCustomersStartLowerButOnlyToALimit() {
		assertEquals(1000, Haggle.fresh(4, 800, 0, 0).share());
		assertEquals(970, Haggle.fresh(4, 800, 2, 0).share());
		assertEquals(900, Haggle.fresh(4, 800, 7, 0).share());
		assertEquals(900, Haggle.fresh(4, 800, Integer.MAX_VALUE, 0).share());
		assertEquals(900, Haggle.fresh(4, 950, 90, 0).lowest(), "the lowest may not be above the start");
	}

	@Test void aNightOfSleepHelps() {
		Haggle h = Haggle.fresh(4, 800, 0, 100);
		assertFalse(h.forgotten(100 + Haggle.FORGOTTEN - 1));
		assertTrue(h.forgotten(100 + Haggle.FORGOTTEN));
	}
}
