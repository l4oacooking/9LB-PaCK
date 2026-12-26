package dev.season.contests;

import dev.season.api.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** The order in which a show goes on. An awards day has one round for each category, a karaoke contest one for each singer. */
public final class Script {
	/** What happens on the stage. PREPARE = the show has not begun. The names are saved, so do not change them. */
	public enum Beat {
		PREPARE, OPENING, CATEGORY, CANDIDATE, SING, VOTE, DRUM, /** The envelope opens. */ OPEN, WINNER, SCORE, TABLE, END;
		/** Goes on by itself when its time is up. */
		public boolean timed() { return this == VOTE || this == DRUM || this == OPEN; }
	}

	/** @param item the candidate that is shown */
	public record Step(Beat beat, int round, int item) {
		public static final Step PREPARE = new Step(Beat.PREPARE, 0, 0);
		Step(Beat beat, int round) { this(beat, round, 0); }
		public boolean on() { return beat != Beat.PREPARE; }
	}

	/** @param vote false if the winner is known without asking anybody */
	public record Round(int candidates, boolean vote) {}

	/** How long people have to vote. */
	static final long AWARD_VOTE = 40 * Clock.SECOND, SONG_VOTE = 25 * Clock.SECOND;
	/** When everybody has voted they still get a moment to change their mind. Not right at the beginning: after a restart, or when somebody just comes in, the others are still on their way. */
	static final long LAST = 2 * Clock.SECOND, SETTLE = 10 * Clock.SECOND;
	/** While a vote waits for people its clock may run so far before it is set back, so that not every tick is a message. */
	private static final long DRIFT = 5 * Clock.SECOND;

	private Script() {}

	/**
	 * When a vote that would end at {@code until} really ends. While nobody who may vote is there, like when a tournament has taken everybody in, it waits.
	 * @param full how long a vote takes @param here who may vote and is in the hall right now @param voted who has voted
	 */
	static <T> long voteEnds(long now, long since, long until, long full, Collection<T> here, Set<T> voted) {
		if (here.isEmpty()) return until < now + full - DRIFT ? now + full : until;
		return until > now + LAST && now - since >= SETTLE && voted.containsAll(here) ? now + LAST : until;
	}

	public static Step next(boolean karaoke, List<Round> rounds, Step now) {
		int r = now.round;
		boolean last = r >= rounds.size() - 1;
		return switch (now.beat) {
			case PREPARE -> new Step(Beat.OPENING, 0);
			case OPENING -> rounds.isEmpty() ? new Step(Beat.END, 0) : begin(karaoke, 0);
			case CATEGORY -> new Step(Beat.CANDIDATE, r);
			case CANDIDATE -> now.item < rounds.get(r).candidates - 1 ? new Step(Beat.CANDIDATE, r, now.item + 1) : new Step(rounds.get(r).vote ? Beat.VOTE : Beat.DRUM, r);
			case SING -> new Step(Beat.VOTE, r);
			case VOTE -> new Step(karaoke ? Beat.SCORE : Beat.DRUM, r);
			case SCORE -> new Step(last ? Beat.DRUM : Beat.TABLE, r);
			case TABLE -> begin(true, r + 1);
			case DRUM -> new Step(Beat.OPEN, r);
			case OPEN -> new Step(Beat.WINNER, r);
			case WINNER -> last ? new Step(Beat.END, r) : begin(karaoke, r + 1);
			case END -> now;
		};
	}

	private static Step begin(boolean karaoke, int round) { return new Step(karaoke ? Beat.SING : Beat.CATEGORY, round); }

	/** One picture back, only among pictures: what has been voted on or won stays. The same step if there is no way back. */
	public static Step back(Step now) {
		if (now.beat != Beat.CANDIDATE) return now;
		return now.item > 0 ? new Step(Beat.CANDIDATE, now.round, now.item - 1) : new Step(Beat.CATEGORY, now.round);
	}
}
