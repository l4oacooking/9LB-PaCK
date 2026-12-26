package dev.season.events;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The lock of the crate. It opens for whoever stands beside it long enough, alone: two people at one lock are in each other's way. */
final class Lock {
	/** 45 seconds. */
	static final int NEEDED = 900;

	private Lock() {}

	/** One tick. Whoever walks away loses what they had, as fast as they got it. */
	static Map<UUID, Integer> turn(Map<UUID, Integer> old, Collection<UUID> beside) {
		if (old.isEmpty() && beside.isEmpty()) return old;
		Map<UUID, Integer> out = new HashMap<>();
		old.forEach((who, ticks) -> { if (beside.contains(who)) out.put(who, ticks); else if (ticks > 1) out.put(who, ticks - 1); });
		if (beside.size() == 1) out.merge(beside.iterator().next(), 1, (a, b) -> Math.min(NEEDED, a + b));
		return Map.copyOf(out);
	}

	/** Who has opened it, or null. */
	static UUID opened(Map<UUID, Integer> turned) {
		for (Map.Entry<UUID, Integer> e : turned.entrySet()) if (e.getValue() >= NEEDED) return e.getKey();
		return null;
	}

	static int furthest(Map<UUID, Integer> turned) { return turned.values().stream().mapToInt(i -> i).max().orElse(0); }
}
