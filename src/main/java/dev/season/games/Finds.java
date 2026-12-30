package dev.season.games;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Who has found what in an item race or on a bingo card. Once ticked it stays ticked, so nobody has to carry everything around. */
public final class Finds<P> {
	private static final class Sheet { long ticks; int count, last; }

	private final int goals;
	private final Map<P, Sheet> sheets = new LinkedHashMap<>();

	public Finds(Collection<P> players, int goals) {
		this.goals = goals;
		players.forEach(p -> sheets.put(p, new Sheet()));
	}

	/** Ticks one thing off. False if it already was, or if they do not take part. */
	public boolean tick(P who, int goal, int time) {
		Sheet s = sheets.get(who);
		if (s == null || goal < 0 || goal >= goals || has(who, goal)) return false;
		s.ticks |= 1L << goal;
		s.count++;
		s.last = time;
		return true;
	}

	public boolean has(P who, int goal) { Sheet s = sheets.get(who); return s != null && (s.ticks >> goal & 1) != 0; }
	/** One bit for each thing. */
	public long ticks(P who) { Sheet s = sheets.get(who); return s == null ? 0 : s.ticks; }
	public int count(P who) { Sheet s = sheets.get(who); return s == null ? 0 : s.count; }
	public boolean done(P who) { return count(who) == goals; }
	public void left(P who) { sheets.remove(who); }

	/** Most ticks first; with the same number, whoever got there earlier. */
	public List<P> standings() {
		List<P> all = new ArrayList<>(sheets.keySet());
		all.sort(Comparator.comparingInt((P p) -> -sheets.get(p).count).thenComparingInt(p -> sheets.get(p).last));
		return all;
	}

	/** The best at this moment; several if they are exactly equal, nobody if nothing was found at all. */
	public List<P> best() {
		List<P> all = standings();
		if (all.isEmpty() || count(all.getFirst()) == 0) return List.of();
		Sheet top = sheets.get(all.getFirst());
		return all.stream().filter(p -> sheets.get(p).count == top.count && sheets.get(p).last == top.last).toList();
	}
}
