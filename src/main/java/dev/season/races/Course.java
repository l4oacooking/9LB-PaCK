package dev.season.races;

/**
 * The way through a track, counted in plates. {@code passed} is how many a racer has gone over since the start: the checkpoints in order, then the finish, then the next lap.
 * @param checkpoints without start and finish
 */
public record Course(int checkpoints, int laps) {
	/** The place of the start in {@link #last}. */
	public static final int START = -1;

	/** Plates in one lap; the finish is one of them. */
	private int lap() { return checkpoints + 1; }
	public int steps() { return lap() * laps; }
	public boolean done(int passed) { return passed >= steps(); }

	/** The plate that comes next: 0 is the first checkpoint, {@link #checkpoints} is the finish. */
	public int next(int passed) { return passed % lap(); }
	/** The plate that was passed last, where a fall leads back to. */
	public int last(int passed) { return passed == 0 ? START : (passed - 1) % lap(); }
	/** The lap somebody is in, beginning with 1. */
	public int lap(int passed) { return Math.min(laps, passed / lap() + 1); }
}
