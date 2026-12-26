package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LockTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

	private static Map<UUID, Integer> after(Map<UUID, Integer> m, int ticks, UUID... who) { for (int i = 0; i < ticks; i++) m = Lock.turn(m, List.of(who)); return m; }

	@Test void fortyFiveSecondsAlone() {
		assertNull(Lock.opened(after(Map.of(), 45 * 20 - 1, A)));
		assertEquals(A, Lock.opened(after(Map.of(), 45 * 20, A)));
	}

	@Test void twoAtTheLockBlockEachOther() {
		Map<UUID, Integer> m = after(Map.of(), 800, A);
		m = after(m, 5000, A, B);
		assertNull(Lock.opened(m));
		assertEquals(800, m.get(A), "stands still, is not lost");
		assertEquals(A, Lock.opened(after(m, 100, A)), "goes on when the other one is gone");
	}

	@Test void whoeverLeavesLosesIt() {
		Map<UUID, Integer> m = after(after(Map.of(), 500, A), 200);
		assertEquals(300, m.get(A));
		m = after(m, 300);
		assertTrue(m.isEmpty(), "forgotten in the end");
	}

	@Test void timeIsNotShared() {
		Map<UUID, Integer> m = after(after(Map.of(), 600, A), 400, B);
		assertNull(Lock.opened(m));
		assertEquals(400, m.get(B));
		assertEquals(400, Lock.furthest(m));
		assertEquals(0, Lock.furthest(Map.of()));
	}

	@Test void nothingChangesWhenNobodyIsThere() { Map<UUID, Integer> m = Map.of(); assertSame(m, Lock.turn(m, List.of()), "or it would be saved every tick"); }
}
