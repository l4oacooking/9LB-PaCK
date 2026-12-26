package dev.season.races;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Where somebody is in a race.
 * @param passed plates they have gone over @param since when they went over the last one @param finish their time, or -1 while they are still on the way @param out they gave up
 */
public record Standing(UUID who, int passed, int since, int finish, boolean out) {
	/** Who is done first, then who is farther, then who was there earlier. Whoever gave up is last. */
	private static final Comparator<Standing> ORDER = Comparator.comparing(Standing::out).thenComparing(s -> s.finish < 0).thenComparingInt(s -> s.finish)
		.thenComparing(Comparator.comparingInt(Standing::passed).reversed()).thenComparingInt(Standing::since);

	public static List<Standing> order(List<Standing> all) { return all.stream().sorted(ORDER).toList(); }

	/** 1 = first. */
	public static int place(List<Standing> all, UUID who) {
		List<Standing> in = order(all);
		for (int i = 0; i < in.size(); i++) if (in.get(i).who.equals(who)) return i + 1;
		return in.size();
	}

	/** "1st", "2nd", "3rd", "11th". */
	public static String word(int place) {
		int t = place % 100;
		return place + (t > 10 && t < 14 ? "th" : switch (place % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; });
	}
}
