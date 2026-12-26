package dev.season.games;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Who is who in a manhunt, and when it is over. */
public final class Hunt<P> {
	public static final int HEAD_START = 60 * 20, HUNT = 12 * 60 * 20;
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

	/** The hunters are let go after the head start. */
	public static boolean on(int time) { return time >= HEAD_START; }

	/** Only hunters and runners can hurt each other, and nobody during the head start. */
	public boolean mayHurt(P a, P b, int time) { return on(time) && (runs(a) && hunts(b) || hunts(a) && runs(b)); }

	/** A runner died or left. */
	public void gone(P p) { runners.remove(p); hunters.remove(p); }

	/** Whose side has won already, before the time is up. Empty = it goes on. */
	public Set<P> winners() { return runners.isEmpty() ? hunters : hunters.isEmpty() ? runners : Set.of(); }
	public boolean over() { return runners.isEmpty() || hunters.isEmpty(); }
	/** Nobody caught them in time. */
	public Set<P> winnersWhenTimeIsUp() { return runners.isEmpty() ? hunters : runners; }
}
