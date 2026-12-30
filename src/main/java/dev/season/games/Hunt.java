package dev.season.games;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Who is who in a manhunt, and when it is over. */
public final class Hunt<P> {
	/** How long the runner has to stay alive, and the most that is added because the hunters have to get there first. */
	public static final int HUNT = 12 * 60 * 20, WAY = 6 * 60 * 20;
	/** The runner stays so close to where the hunt began, and hunters who are much too far away are put nearer. */
	public static final int WALL = 300, FAR = 2000, NEARER = 1000;
	/** How long a hunter who fell waits at the start. */
	public static final int BREATH = 15 * 20;

	private final Set<P> runners, hunters = new LinkedHashSet<>();

	public Hunt(Collection<P> players, Set<P> runners) {
		this.runners = new LinkedHashSet<>(runners);
		for (P p : players) if (!runners.contains(p)) hunters.add(p);
	}

	/** Still running. */
	public Set<P> runners() { return runners; }
	public Set<P> hunters() { return hunters; }
	public boolean runs(P p) { return runners.contains(p); }
	public boolean hunts(P p) { return hunters.contains(p); }

	/** When the time is up, if the nearest hunter is so many blocks away at first: what they walk there does not count. */
	public static int ends(double blocks) { return HUNT + (int) Math.min(WAY, blocks / 4.3 * 20); }

	/** Only hunters and runners can hurt each other. */
	public boolean mayHurt(P a, P b) { return runs(a) && hunts(b) || hunts(a) && runs(b); }

	/** A runner died or left. */
	public void gone(P p) { runners.remove(p); hunters.remove(p); }

	/** Whose side has won already, before the time is up. Empty = it goes on. */
	public Set<P> winners() { return runners.isEmpty() ? hunters : hunters.isEmpty() ? runners : Set.of(); }
	public boolean over() { return runners.isEmpty() || hunters.isEmpty(); }
	/** Nobody caught them in time. */
	public Set<P> winnersWhenTimeIsUp() { return runners.isEmpty() ? hunters : runners; }
}
