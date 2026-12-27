package dev.season.arena;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What people have paid for the running tournament. It never changes, so whoever takes it off the disk first and pays it out then can do so only once. Knows nothing about Minecraft.
 * @param fees what everybody pays to play @param costs what the one who started it has paid for that: it belongs to the winner as soon as everybody is inside, also if they give up themselves
 */
record Pot(Map<UUID, Long> fees, Map<UUID, Long> costs) {
	static final Pot EMPTY = new Pot(Map.of(), Map.of());

	Pot { fees = Map.copyOf(fees); costs = Map.copyOf(costs); }

	Pot fee(UUID who, long money) { return new Pot(plus(fees, who, money), costs); }
	Pot cost(UUID who, long money) { return new Pot(fees, plus(costs, who, money)); }
	/** They get their fee back, but the tournament goes on. */
	Pot withoutFee(UUID who) {
		Map<UUID, Long> left = new HashMap<>(fees);
		left.remove(who);
		return new Pot(left, costs);
	}

	/** What the winners share. */
	long all() { return sum(fees) + sum(costs); }
	/** What everybody gets back if nobody wins it. */
	Map<UUID, Long> back() {
		Map<UUID, Long> all = new HashMap<>(fees);
		costs.forEach((who, money) -> all.merge(who, money, Long::sum));
		return all;
	}
	boolean isEmpty() { return fees.isEmpty() && costs.isEmpty(); }

	private static long sum(Map<UUID, Long> of) { return of.values().stream().mapToLong(Long::longValue).sum(); }
	private static Map<UUID, Long> plus(Map<UUID, Long> to, UUID who, long money) {
		if (money <= 0) return to;
		Map<UUID, Long> more = new HashMap<>(to);
		more.merge(who, money, Long::sum);
		return more;
	}
}
