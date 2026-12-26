package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NearTest {
	@Test void theHeartBeatsFasterTheCloserTheyAre() {
		assertEquals(0, Near.heartbeat(30));
		int last = 1000;
		for (double d : new double[] {24, 13, 3}) { int now = Near.heartbeat(d); assertTrue(now > 0 && now < last); last = now; }
	}

	@Test void theWordsGetFartherWithTheDistance() {
		List<String> words = new ArrayList<>();
		for (int d = 0; d < 400; d++) if (!words.contains(Near.words(d))) words.add(Near.words(d));
		assertEquals(List.of("right here", "very close", "close", "far", "very far"), words);
	}

	@Test void clockNeverShowsZeroTooEarly() {
		assertEquals("1:35", Near.clock(95 * 20));
		assertEquals("0:01", Near.clock(1));
		assertEquals("0:00", Near.clock(0));
		assertEquals("12:00", Near.clock(12 * 1200));
	}
}
