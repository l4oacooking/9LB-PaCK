package dev.season.workers;

import java.util.random.RandomGenerator;

/**
 * One round of haggling between a player and a worker. It works on a share of the asking price in thousandths, so changing the job in between does not start it again.
 * @param share what they ask now, 1000 = the full price @param lowest what they would never go below; the player is not told
 * @param patience how many more pushes they take @param last the player has named their last offer: nothing moves any more @param at when the last push was
 */
public record Haggle(int share, int lowest, int patience, boolean last, Mood mood, long at) {
	/** What a player can say. */
	public enum Move {
		LESS("A little less", 1), HALF("Half!", 2), LAST("My last offer", 1);

		public final String words;
		final int cost;
		Move(String words, int cost) { this.words = words; this.cost = cost; }
		public static Move of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
	}

	/** How they take it. {@code FLOOR}: this is as low as they go. {@code DONE}: they do not talk to this player for a while. */
	public enum Reply { LOWER, NO, LAUGHED, LAUGHED_LOWER, FLOOR, LAST_YES, LAST_NO, ANGRY, DONE }

	public record Answer(Haggle next, Reply reply) {}

	/** After this long without a word they start fresh. */
	public static final long FORGOTTEN = 24_000;
	/** So long they are done with somebody who went too far. */
	public static final long DONE_FOR = 2 * 24_000;
	private static final int DISCOUNT_PER_DEAL = 15, MOST_DISCOUNT = 100;

	/** @param deals how often this player has hired them: a good customer starts lower */
	public static Haggle fresh(int patience, int lowest, int deals, long now) {
		int share = 1000 - discount(deals);
		return new Haggle(share, Math.min(lowest, share), patience, false, deals > 0 ? Mood.HAPPY : Mood.CALM, now);
	}

	/** In thousandths. */
	public static int discount(int deals) { return (int) Math.min((long) Math.max(deals, 0) * DISCOUNT_PER_DEAL, MOST_DISCOUNT); }

	public boolean forgotten(long now) { return now - at >= FORGOTTEN; }

	/** @param floor the share below which this job makes no sense, whatever the mood */
	public Answer push(Move move, int floor, RandomGenerator r, long now) {
		if (last) return new Answer(this, Reply.LAST_NO);
		int left = patience - move.cost;
		if (left < 0) {
			if (mood == Mood.ANGRY) return new Answer(new Haggle(share, lowest, 0, true, Mood.ANGRY, now), Reply.DONE);
			// Too much: it gets dearer than it was at the start, and the next push is the last.
			return new Answer(new Haggle(Math.max(share, 1000) + 150 + r.nextInt(150), lowest, 0, false, Mood.ANGRY, now), Reply.ANGRY);
		}
		Mood face = mood == Mood.ANGRY || left == 0 ? Mood.ANNOYED : left <= 2 ? Mood.CALM : mood;
		int low = Math.max(lowest, floor), gap = share - low;
		if (gap <= 0) return new Answer(new Haggle(share, lowest, left, move == Move.LAST, face, now), Reply.FLOOR);
		return switch (move) {
			case LESS -> r.nextInt(100) < 22 ? new Answer(new Haggle(share, lowest, left, false, face, now), Reply.NO)
				: new Answer(new Haggle(down(gap, 25 + r.nextInt(20), low), lowest, left, false, face, now), Reply.LOWER);
			case HALF -> r.nextInt(100) < 35 ? new Answer(new Haggle(down(gap, 55 + r.nextInt(25), low), lowest, left, false, face, now), Reply.LAUGHED_LOWER)
				: new Answer(new Haggle(share, lowest, left, false, face == Mood.HAPPY ? Mood.CALM : Mood.ANNOYED, now), Reply.LAUGHED);
			case LAST -> r.nextInt(100) < 35 + 12 * left ? new Answer(new Haggle(down(gap, 50 + r.nextInt(30), low), lowest, left, true, face, now), Reply.LAST_YES)
				: new Answer(new Haggle(share, lowest, left, true, Mood.ANNOYED, now), Reply.LAST_NO);
		};
	}

	/** Down by a part of the room that is left, but by at least one percent of the price, so that the player sees something happen. */
	private int down(int gap, int percent, int low) { return Math.max(low, share - Math.max(10, gap * percent / 100)); }

	public boolean over() { return last; }
}
