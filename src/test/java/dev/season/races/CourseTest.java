package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CourseTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

	@Test void aStraightTrack() {
		Course c = new Course(2, 1);
		assertEquals(3, c.steps());
		assertEquals(List.of(0, 1, 2), List.of(c.next(0), c.next(1), c.next(2)), "checkpoint 1, checkpoint 2, finish");
		assertEquals(List.of(Course.START, 0, 1), List.of(c.last(0), c.last(1), c.last(2)), "a fall leads back to the plate before");
		assertFalse(c.done(2));
		assertTrue(c.done(3));
	}

	@Test void lapsGoOnWithTheFirstCheckpoint() {
		Course c = new Course(2, 3);
		assertEquals(9, c.steps());
		assertEquals(0, c.next(3), "after the finish line comes checkpoint 1 again");
		assertEquals(2, c.last(3), "a fall in the second lap leads to the finish line, not to the start of all");
		assertEquals(List.of(1, 1, 2, 3, 3), List.of(c.lap(0), c.lap(2), c.lap(3), c.lap(6), c.lap(9)));
	}

	@Test void aSprintHasOnlyAFinish() {
		Course c = new Course(0, 1);
		assertEquals(1, c.steps());
		assertEquals(0, c.next(0));
		assertTrue(c.done(1));
	}

	@Test void progressCountsPlatesAndStops() {
		Progress p = new Progress(A, new Course(1, 2));
		assertFalse(p.pass(20));
		assertFalse(p.pass(55));
		assertFalse(p.pass(80));
		assertEquals(2, p.lap());
		assertTrue(p.pass(130));
		assertEquals(130, p.finish());
		assertEquals(List.of(20, 55, 80, 130), p.splits());
		assertFalse(p.pass(140), "nothing counts after the finish");
		p.stop("Too late");
		assertEquals("", p.out(), "who has finished cannot be thrown out");
	}

	@Test void whoIsOutPassesNothing() {
		Progress p = new Progress(A, new Course(1, 1));
		p.pass(10);
		p.stop("Elytra");
		p.stop("Something else");
		assertEquals("Elytra", p.out(), "the first reason stays");
		assertFalse(p.pass(20));
		assertEquals(-1, p.finish());
		assertFalse(p.running());
	}

	@Test void comparesOnlyRunsOnTheSameCourse() {
		Progress p = new Progress(A, new Course(1, 1));
		Time best = new Time(B, 100, List.of(40, 100), 0);
		assertNull(p.apart(best), "nothing to compare before the first plate");
		p.pass(47);
		assertEquals(7, p.apart(best));
		assertNull(p.apart(null));
		assertNull(p.apart(new Time(B, 100, List.of(100), 0)), "a run from before the track was changed");
	}

	@Test void orderOfTheRace() {
		Standing slow = new Standing(A, 5, 90, 120, false), fast = new Standing(B, 5, 80, 100, false), onTheWay = new Standing(C, 4, 60, -1, false);
		assertEquals(List.of(fast, slow, onTheWay), Standing.order(List.of(onTheWay, slow, fast)));
		Standing first = new Standing(A, 3, 50, -1, false), later = new Standing(B, 3, 60, -1, false), behind = new Standing(C, 2, 10, -1, false);
		assertEquals(List.of(first, later, behind), Standing.order(List.of(behind, later, first)));
		assertEquals(3, Standing.place(List.of(new Standing(A, 9, 1, -1, true), behind, later), A), "whoever gave up is last, however far they were");
	}

	@Test void words() { assertEquals(List.of("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "111th"), java.util.stream.Stream.of(1, 2, 3, 4, 11, 12, 13, 21, 22, 111).map(Standing::word).toList()); }
}
