package dev.season.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

/** Decides what goes into an issue. */
final class Press {
	/** A new paper every 2 game days, if anything happened. */
	static final long EVERY = 2 * Schedule.DAY;
	/** What did not fit gets a second chance, but nobody wants old news. */
	private static final long STALE = 4 * Schedule.DAY;
	static final int STORIES = 8;

	/** @param issue what is printed, the big story first @param rest what waits for the next one */
	record Choice<T> (List<T> issue, List<T> rest) {}

	private static final Pattern LOAN = Pattern.compile(", \\$[\\d,]+ to the loan$");

	private Press() {}

	/** Whether a line in somebody's account is a sale to the bank. What is sold to other players says to whom, and the market tells us about it by itself. */
	static boolean soldToBank(String why) { return why.startsWith("Sold ") && !LOAN.matcher(why).replaceFirst("").contains(" to "); }

	/** Whether another part of the mod has written about the same night in the wrong bed, so that it is not in the paper twice. @param group of our own story @param name of the one who slept there */
	static boolean sameNight(String story, String group, String name) { return group.startsWith("bed ") && story.contains(name) && Pattern.compile("\\b(bed|sleep\\w*|slept)\\b", Pattern.CASE_INSENSITIVE).matcher(story).find(); }

	/**
	 * The best stories, but not five times the same thing.
	 * @param group what kind of story it is @param who whom it is about, null = nobody in particular
	 */
	static <T> Choice<T> choose(List<T> all, long now, ToIntFunction<T> weight, ToLongFunction<T> at, Function<T, String> group, Function<T, Object> who) {
		List<T> sorted = new ArrayList<>(all);
		sorted.sort(Comparator.comparingInt(weight).reversed().thenComparing(Comparator.comparingLong(at).reversed()));
		List<T> issue = new ArrayList<>(), left = new ArrayList<>();
		Map<Object, Integer> seen = new HashMap<>();
		for (T t : sorted) {
			String g = "group " + group.apply(t);
			Object w = who.apply(t);
			if (issue.size() < STORIES && seen.getOrDefault(g, 0) < 2 && (w == null || seen.getOrDefault(w, 0) < 3)) {
				issue.add(t);
				seen.merge(g, 1, Integer::sum);
				if (w != null) seen.merge(w, 1, Integer::sum);
			} else left.add(t);
		}
		left.removeIf(t -> now - at.applyAsLong(t) > STALE);
		return new Choice<>(List.copyOf(issue), List.copyOf(left));
	}
}
