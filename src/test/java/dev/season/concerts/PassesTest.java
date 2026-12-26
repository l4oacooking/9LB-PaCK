package dev.season.concerts;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PassesTest {
	private static final double HALF = .3;

	/** Walks along the line through the gate and says whether the pass is used up afterwards. */
	private static boolean walk(double... places) { return walkBeside(0, places); }
	private static boolean walkBeside(double side, double... places) {
		int s = Passes.AWAY;
		double[] was = null;
		for (double d : places) {
			double[] now = {d, side, 0};
			s = Passes.step(s, Passes.in(d, side, 0), was != null && Passes.crossed(was, now), d);
			if (s == Passes.THROUGH) return true;
			was = now;
		}
		return false;
	}

	@Test void closedFromOutsideWithoutPaying() {
		assertFalse(Passes.open(false, false, 2, HALF));
		assertFalse(Passes.open(false, false, HALF + Passes.THICK, HALF), "leaning against it");
		assertFalse(Passes.open(false, false, HALF + Passes.THICK - 1e-7, HALF), "rounding does not open it");
	}

	@Test void openForPaidAndFree() {
		assertTrue(Passes.open(true, false, 2, HALF));
		assertTrue(Passes.open(false, true, .5, HALF));
	}

	@Test void everybodyMayLeave() {
		for (double d = -1; d < HALF; d += .05) assertTrue(Passes.open(false, false, d, HALF), "at " + d);
	}

	@Test void goingInUsesThePass() { assertTrue(walk(1.2, .7, .3, -.1, -.5, -.9)); }
	@Test void turningAroundUsesNothing() { assertFalse(walk(1.2, .7, .3, -.1, -.4, .2, .7, 1)); }
	@Test void leavingUsesNothing() { assertFalse(walk(-1, -.7, 0, .5, 1)); }
	@Test void outAndInAgainUsesItOnce() { assertTrue(walk(-1, -.7, 0, .5, 1, .7, 0, -.7, -1)); }
	@Test void walkingAroundTheBuildingUsesNothing() { assertFalse(walkBeside(1, 3, 2, 1, .5, .1, -.1, -.5, -1, -2)); assertFalse(walkBeside(-3, 3, 1, -1, -2)); }
	@Test void somebodyFastUsesThePassToo() {
		assertTrue(walk(3, 2, 1, -1, -2), "over the gate in one tick");
		assertTrue(walk(1, -.3, -1), "seen in it once, when already behind the middle");
		assertTrue(walk(1, .3, -1), "seen in it once, still in front");
		assertFalse(walk(1, -.3, 1), "in and out again on the same side");
		assertFalse(walk(-1, 1), "out in one tick");
		assertTrue(walk(-1, 1, -1), "and in again");
	}
	@Test void anotherFloorIsNotTheGate() { assertFalse(Passes.crossed(new double[] {1, 0, 4}, new double[] {-1, 0, 4})); assertTrue(Passes.crossed(new double[] {1, 0, 0}, new double[] {-1, .6, 0})); }
}
