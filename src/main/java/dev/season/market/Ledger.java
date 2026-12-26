package dev.season.market;

import java.util.ArrayList;
import java.util.List;

/**
 * What a stall sold in the last minutes. The game writes blocks to disk within seconds, but money only every few minutes: after a crash the goods would be gone and the money would never have
 * been paid. So a stall numbers its sales, the list that is saved together with the money knows the last number, and what the money knows nothing about comes back.
 *
 * @param sales how many there ever were @param recent the latest, oldest first
 */
public record Ledger<T>(long sales, List<Sale<T>> recent) {
	/** Longer than the time between two saves of the world. */
	public static final long KEPT = 10 * 60 * 20;
	/** Somebody clicking like mad must not make the block too big to save. */
	public static final int MOST = 200;

	/** @param at in ticks of play */
	public record Sale<T>(long number, long at, T what, int pieces) {}

	public Ledger { recent = List.copyOf(recent); }
	public static <T> Ledger<T> empty() { return new Ledger<>(0, List.of()); }

	public Ledger<T> with(T what, int pieces, long now) {
		List<Sale<T>> all = new ArrayList<>(recent);
		all.removeIf(s -> now - s.at > KEPT);
		all.add(new Sale<>(sales + 1, now, what, pieces));
		if (all.size() > MOST) all.removeFirst();
		return new Ledger<>(sales + 1, all);
	}

	/** Sales that never happened, as far as the saved money knows. Older ones were saved long ago, whatever number somebody comes with; their goods must not come back. */
	public List<Sale<T>> lost(long saved, long now) { return recent.stream().filter(s -> s.number > saved && now - s.at <= KEPT).toList(); }
	/** The same without them. */
	public Ledger<T> upTo(long saved) { return saved == sales ? this : new Ledger<>(saved, recent.stream().filter(s -> s.number <= saved).toList()); }
}
