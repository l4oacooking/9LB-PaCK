package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScheduleTest {
	@Test void threeToFiveDays() {
		assertEquals(3 * Schedule.DAY, Schedule.gap(0));
		assertEquals(5 * Schedule.DAY, Schedule.gap(1));
		Random r = new Random(1);
		for (int i = 0; i < 500; i++) { long g = Schedule.gap(r.nextDouble()); assertTrue(g >= 72_000 && g <= 120_000, "" + g); }
	}

	@Test void neverTheSameTwice() {
		Random r = new Random(2);
		String last = "";
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 2000; i++) {
			String k = Schedule.pick(last, r.nextDouble());
			assertNotEquals(last, k);
			assertFalse(k.isEmpty());
			seen.add(k);
			last = k;
		}
		assertEquals(Set.of("crash", "cart", "fishing"), seen);
		assertEquals("fishing", Schedule.pick("", 0.9999999), "the edge of the dice");
	}

	@Test void everySurpriseTheDirectorKnowsHasATurn() {
		// The full moon comes by itself, all others are picked.
		assertEquals("cart", Schedule.pick("crash", 0));
		assertEquals("crash", Schedule.pick("moon", 0), "after a moon night everything is possible");
	}

	@Test void onlyRealFullMoonsCount() {
		long dusk = 13_100;
		assertTrue(Schedule.moonNight(8 * Schedule.DAY + dusk, 5 * Schedule.DAY, 0));
		assertTrue(Schedule.moonNight(16 * Schedule.DAY + dusk, 5 * Schedule.DAY, .69));
		assertFalse(Schedule.moonNight(16 * Schedule.DAY + dusk, 5 * Schedule.DAY, .71), "not every one of them");
		assertFalse(Schedule.moonNight(dusk, 5 * Schedule.DAY, 0), "nobody has a sword in the first night");
		assertFalse(Schedule.moonNight(9 * Schedule.DAY + dusk, 5 * Schedule.DAY, 0));
		assertFalse(Schedule.moonNight(8 * Schedule.DAY + 6000, 5 * Schedule.DAY, 0), "at noon");
		assertFalse(Schedule.moonNight(8 * Schedule.DAY + dusk, 100, 0), "right after another surprise");
	}

	@Test void aloneItIsNoRace() {
		assertFalse(Schedule.enough(0, 0));
		assertFalse(Schedule.enough(1, 1), "the plan says while two or more play");
		assertFalse(Schedule.enough(3, 0), "everybody is in the Nether, nobody would see it");
		assertTrue(Schedule.enough(2, 1));
	}

	@Test void nights() {
		assertFalse(Schedule.night(12_999));
		assertTrue(Schedule.night(13_000) && Schedule.night(3 * Schedule.DAY + 22_999));
		assertFalse(Schedule.night(23_000));
	}
}
