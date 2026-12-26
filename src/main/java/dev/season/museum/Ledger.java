package dev.season.museum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The big book of the museum: who brought the first one of each kind. What is written stays, also when the thing goes home again. Unchangeable, every entry makes a new one.
 * @param finds by the id of the exhibit, oldest first
 * @param reached the last milestone that was paid
 */
public record Ledger(Map<String, Find> finds, int reached) {
	/** @param at the game's clock @param pay what the museum paid for it */
	public record Find(UUID who, long at, long pay) {}
	/** What everybody gets when the museum has this many kinds. */
	public record Milestone(int count, long pay, String headline) {}
	/** @param kinds how many different things @param pay what they got for them in all @param best the most valuable of them */
	public record Finder(UUID who, int kinds, long pay, String best) {}

	public static final Ledger EMPTY = new Ledger(Map.of(), 0);
	public static final List<Milestone> MILESTONES = List.of(new Milestone(25, 100, "The museum has 25 exhibits"), new Milestone(50, 250, "50 exhibits: the museum is growing"),
		new Milestone(100, 500, "100 exhibits: people come from far away"), new Milestone(200, 1000, "200 exhibits: the greatest museum in the world"));

	public Ledger { finds = Collections.unmodifiableMap(new LinkedHashMap<>(finds)); }

	public int count() { return finds.size(); }
	public boolean has(String id) { return finds.containsKey(id); }
	public Find find(String id) { return finds.get(id); }

	/** With one more entry. A kind that is already in the book changes nothing: the first one stays the first one. */
	public Ledger with(Exhibit e, UUID who, long at) {
		if (has(e.id())) return this;
		Map<String, Find> more = new LinkedHashMap<>(finds);
		more.put(e.id(), new Find(who, at, e.pay()));
		return new Ledger(more, reached);
	}

	/** Milestones that were reached and not paid yet. */
	public List<Milestone> due() { return MILESTONES.stream().filter(m -> m.count > reached && m.count <= count()).toList(); }
	public Ledger paid(Milestone m) { return new Ledger(finds, Math.max(reached, m.count)); }
	/** The next one to reach, or null after the last. */
	public static Milestone next(int count) { return MILESTONES.stream().filter(m -> m.count > count).findFirst().orElse(null); }

	/** Whoever found the most comes first; with as many kinds the more valuable ones win. */
	public List<Finder> finders() {
		Map<UUID, Finder> all = new HashMap<>();
		finds.forEach((id, f) -> all.merge(f.who, new Finder(f.who, 1, f.pay, id), (a, b) -> new Finder(a.who, a.kinds + 1, a.pay + b.pay, finds.get(b.best).pay > finds.get(a.best).pay ? b.best : a.best)));
		List<Finder> list = new ArrayList<>(all.values());
		list.sort(Comparator.comparingInt(Finder::kinds).thenComparingLong(Finder::pay).reversed().thenComparing(Finder::who));
		return list;
	}
}
