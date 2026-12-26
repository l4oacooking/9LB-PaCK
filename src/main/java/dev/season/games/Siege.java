package dev.season.games;

/** The rhythm of the monster waves: rest, wave, rest, wave. */
public final class Siege {
	public static final int FIRST = 12 * 20, REST = 20 * 20;
	/** If a wave is not beaten by then, the next one comes on top of it. So nobody can wait forever with one monster left. */
	public static final int PATIENCE = 100 * 20;

	public enum Step {
		NONE,
		/** A new wave comes in. */
		WAVE,
		/** All beaten: rest, and the chest is filled again. */
		REST,
		/** The last wave is beaten. */
		WON
	}

	private int wave, survived, until = FIRST, since;
	private boolean resting = true;

	/** The wave that runs or was the last one, 0 before the first. */
	public int wave() { return wave; }
	public boolean resting() { return resting; }
	public int survived() { return survived; }
	/** Ticks until the next wave comes: the end of the rest, or of their patience. 0 = nothing more is coming. */
	public int next(int time) { return resting ? Math.max(0, until - time) : wave == Waves.last() ? 0 : Math.max(0, since + PATIENCE - time); }

	/** @param monsters how many are still standing or on their way in */
	public Step tick(int time, int monsters) {
		if (resting) return time < until ? Step.NONE : start(time);
		if (monsters == 0) {
			survived = wave;
			if (wave == Waves.last()) return Step.WON;
			resting = true;
			until = time + REST;
			return Step.REST;
		}
		return wave < Waves.last() && time - since >= PATIENCE ? start(time) : Step.NONE;
	}

	private Step start(int time) {
		if (!resting) survived = wave;
		resting = false;
		since = time;
		wave++;
		return Step.WAVE;
	}
}
