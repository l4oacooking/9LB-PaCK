package dev.season.workers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.random.RandomGenerator;

/** How many people work in a village, and what they are by trade. */
final class Village {
	static final int LEAST = 3, MOST = 5;

	private Village() {}

	/** Three in a small village, five in a large one. */
	static int size(int houses) { return houses < 10 ? LEAST : houses < 18 ? 4 : MOST; }

	/** So many more trades for a village: first those that nobody there has, so that one village can do as many things as possible. */
	static List<Trade> trades(Collection<Trade> there, int count, RandomGenerator r) {
		List<Trade> all = new ArrayList<>(there), more = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			long least = Long.MAX_VALUE;
			for (Trade t : Trade.values()) least = Math.min(least, all.stream().filter(x -> x == t).count());
			long few = least;
			List<Trade> free = java.util.Arrays.stream(Trade.values()).filter(t -> all.stream().filter(x -> x == t).count() == few).toList();
			Trade t = free.get(r.nextInt(free.size()));
			all.add(t);
			more.add(t);
		}
		return more;
	}
}
