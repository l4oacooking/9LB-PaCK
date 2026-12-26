package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TimeTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);
	private static Time t(UUID who, int ticks) { return new Time(who, ticks, List.of(ticks), 5); }

	@Test void everybodyIsInTheListOnceWithTheirBest() {
		List<Time> all = Time.with(Time.with(Time.with(List.of(), t(A, 200)), t(B, 150)), t(C, 180));
		assertEquals(List.of(B, C, A), all.stream().map(Time::who).toList());
		assertSame(all, Time.with(all, t(A, 230)), "a slower run changes nothing");
		List<Time> better = Time.with(all, t(A, 100));
		assertEquals(List.of(A, B, C), better.stream().map(Time::who).toList());
		assertEquals(100, Time.of(better, A).ticks());
		assertNull(Time.of(better, new UUID(0, 7)));
	}

	@Test void ofTwoEqualTimesTheFirstStaysAhead() { assertEquals(List.of(A, B), Time.with(Time.with(List.of(), t(A, 150)), t(B, 150)).stream().map(Time::who).toList()); }

	@Test void aRecordHasToBeFaster() {
		assertTrue(Time.record(List.of(), 999));
		assertFalse(Time.record(List.of(t(A, 150)), 150));
		assertTrue(Time.record(List.of(t(A, 150)), 149));
	}

	@Test void text() {
		assertEquals("0:00.05", Time.text(1));
		assertEquals("0:45.35", Time.text(907));
		assertEquals("12:03.00", Time.text(12 * 1200 + 60));
		assertEquals("1:02:03.45", Time.text(72000 + 2 * 1200 + 69));
		assertEquals("+0.35", Time.apart(7));
		assertEquals("-1.20", Time.apart(-24));
		assertEquals("+0.00", Time.apart(0));
		assertEquals("-1:10.00", Time.apart(-1400));
	}

	@Test void survivesTheDisk() {
		Time run = new Time(A, 300, List.of(100, 300), 77);
		assertEquals(run, Time.CODEC.parse(JsonOps.INSTANCE, Time.CODEC.encodeStart(JsonOps.INSTANCE, run).getOrThrow()).getOrThrow());
	}
}
