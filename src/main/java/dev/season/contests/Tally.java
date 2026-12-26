package dev.season.contests;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Counting votes and sharing out the pot. */
public final class Tally {
	public static final int MOST_POINTS = 10;

	/** The points a singer got. Compared by the average, so it does not matter how many people were there. */
	public record Score(int sum, int votes) implements Comparable<Score> {
		public static Score of(Collection<Integer> points) { return new Score(points.stream().mapToInt(Integer::intValue).sum(), points.size()); }
		/** Exact, without rounding: a/b against c/d is a*d against c*b. Nobody voted = below everything. */
		@Override public int compareTo(Score o) { return votes == 0 || o.votes == 0 ? Integer.compare(votes, o.votes) == 0 ? 0 : votes == 0 ? -1 : 1 : Long.compare((long) sum * o.votes, (long) o.sum * votes); }
		/** Tenths, for the screen: 84 is 8.4. -1 = nobody voted. */
		public int tenths() { return votes == 0 ? -1 : (int) Math.round(sum * 10.0 / votes); }
		public static String text(int tenths) { return tenths < 0 ? "-" : String.format(Locale.ROOT, "%d.%d", tenths / 10, tenths % 10); }
	}

	private Tally() {}

	/** How many votes each candidate has. Votes for somebody who does not exist are ignored. */
	public static int[] count(int candidates, Collection<Integer> votes) {
		int[] n = new int[candidates];
		for (int v : votes) if (v >= 0 && v < candidates) n[v]++;
		return n;
	}

	/** Everybody with the most votes, in their order. Nobody if there was no vote at all. */
	public static List<Integer> winners(int candidates, Collection<Integer> votes) {
		int[] n = count(candidates, votes);
		int most = 0;
		for (int v : n) most = Math.max(most, v);
		List<Integer> best = new ArrayList<>();
		for (int i = 0; i < candidates && most > 0; i++) if (n[i] == most) best.add(i);
		return best;
	}

	/** Places from the best to the worst; equal ones stay in their order. */
	public static List<Integer> ranking(List<Score> scores) {
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < scores.size(); i++) order.add(i);
		order.sort(Collections.reverseOrder((a, b) -> scores.get(a).compareTo(scores.get(b))));
		return order;
	}

	/** 1 for the best; equal scores share a place. */
	public static int place(List<Score> scores, int who) { return 1 + (int) scores.stream().filter(s -> s.compareTo(scores.get(who)) > 0).count(); }

	/** Everybody with the best score. Nobody if nobody got a vote. */
	public static List<Integer> best(List<Score> scores) {
		List<Integer> best = new ArrayList<>();
		for (int i = 0; i < scores.size(); i++) if (scores.get(i).votes > 0 && place(scores, i) == 1) best.add(i);
		return best;
	}

	/** Equal parts of whole dollars; the first ones get the dollars that are left over. */
	public static List<Long> split(long pot, int among) {
		List<Long> parts = new ArrayList<>();
		for (int i = 0; i < among; i++) parts.add(pot / among + (i < pot % among ? 1 : 0));
		return parts;
	}
}
