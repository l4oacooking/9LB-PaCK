package dev.season.games;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Who hides, who seeks, and when the hiders glow. */
public final class Seek<P> {
	public static final int COUNT = 60 * 20, SEEK = 8 * 60 * 20;
	/** The hiders glow every two minutes in the second half, for this long. */
	public static final int GLOW_EVERY = 2 * 60 * 20, GLOW = 4 * 20, WARNING = 10 * 20;

	private final Set<P> hiders = new LinkedHashSet<>(), seekers, first;
	private final List<P> found = new ArrayList<>();

	public Seek(Collection<P> players, Set<P> seekers) {
		this.seekers = new LinkedHashSet<>(seekers);
		first = new LinkedHashSet<>(seekers);
		for (P p : players) if (!seekers.contains(p)) hiders.add(p);
	}

	public Set<P> hiders() { return hiders; }
	public Set<P> seekers() { return seekers; }
	/** The seekers who were drawn, not those who were found. They win if nobody stays hidden. */
	public Set<P> first() { return first; }
	/** In the order they were found. */
	public List<P> found() { return found; }

	public static boolean on(int time) { return time >= COUNT; }

	/** A seeker has hit somebody. True = that was a hider, who seeks from now on. */
	public boolean hit(P by, P who, int time) { return on(time) && seekers.contains(by) && reveal(who); }

	/** A hider is out of hiding, by a hit or because they died. */
	public boolean reveal(P who) {
		if (!hiders.remove(who)) return false;
		seekers.add(who);
		found.add(who);
		return true;
	}

	/** Somebody went home. If that was the last seeker, one of the hiders has to take over; it is returned, else null. */
	public P left(P who, Random random) {
		hiders.remove(who);
		seekers.remove(who);
		first.remove(who);
		if (!seekers.isEmpty() || hiders.size() < 2) return null;
		P next = new ArrayList<>(hiders).get(random.nextInt(hiders.size()));
		hiders.remove(next);
		seekers.add(next);
		first.add(next);
		return next;
	}

	/** Everybody is found, or nobody is left who could look. */
	public boolean over() { return hiders.isEmpty() || seekers.isEmpty(); }
	/** Whoever is still hidden; if there is nobody, the seekers who began. */
	public Set<P> winners() { return !hiders.isEmpty() ? hiders : first.isEmpty() ? seekers : first; }

	private static int sinceHalf(int time) { return time - COUNT - SEEK / 2; }
	/** The moment at which all hiders begin to glow. */
	public static boolean glows(int time) { int t = sinceHalf(time); return t >= 0 && t < SEEK / 2 && t % GLOW_EVERY == 0; }
	/** Some seconds before it, for a warning. */
	public static boolean glowsSoon(int time) { return glows(time + WARNING); }
	/** Ticks until the next glow, -1 = none is coming. */
	public static int nextGlow(int time) {
		int t = Math.max(0, sinceHalf(time)), next = (t + GLOW_EVERY - 1) / GLOW_EVERY * GLOW_EVERY;
		return next >= SEEK / 2 ? -1 : COUNT + SEEK / 2 + next - time;
	}
}
