package dev.season.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** What a tournament pays. */
final class Prizes {
	/** What the bank adds for each player, and how often it does so for one kind of game. Otherwise two friends could play the same game all day for money. */
	static final long PER_PLAYER = 100, EVERY = 2 * 20 * 60 * 20;
	/** How long somebody has to be in a match for all of that money. For less time there is less, because otherwise it pays to start one game after the other and to give up at once. */
	static final int FULL = 3 * 60 * 20;
	/** For a kind of game the bank has never paid for: as if that was a whole pause before the beginning. */
	static final long NEVER = -EVERY;

	private Prizes() {}

	/** @param inside for each player how many ticks they were in the match @param lastPaid see {@link #paidAt} */
	static long bank(Collection<Integer> inside, long lastPaid, long now) { return pause(lastPaid, now) == 0 ? inside.stream().mapToLong(t -> PER_PLAYER * Math.min(t, FULL) / FULL).sum() : 0; }

	/** What to remember when the bank pays for a match of so many ticks. The pause is only as long as the match was worth, so nobody can use it up for the others by giving up. */
	static long paidAt(int ticks, long now) { return now - EVERY + EVERY * Math.min(ticks, FULL) / FULL; }

	/** Ticks until the bank adds money for this kind of game again. */
	static long pause(long lastPaid, long now) { return Math.max(0, lastPaid + EVERY - now); }

	/** Splits the pot into whole dollars; nothing gets lost, the first ones get what cannot be divided. */
	static List<Long> shares(long pot, int winners) {
		List<Long> out = new ArrayList<>();
		for (int i = 0; i < winners; i++) out.add(pot / winners + (i < pot % winners ? 1 : 0));
		return out;
	}
}
