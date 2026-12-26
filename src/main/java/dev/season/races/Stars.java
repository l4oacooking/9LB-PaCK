package dev.season.races;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** The votes of a build battle: 1 to 5 stars for everybody else's plot. What counts is the average, so a plot is not worse off because somebody did not vote. */
final class Stars {
	private final Map<UUID, Map<UUID, Integer>> votes = new HashMap<>();

	/** The last vote counts. False if it is not a vote: for oneself, or not 1 to 5. */
	boolean vote(UUID who, UUID plot, int stars) {
		if (who.equals(plot) || stars < 1 || stars > 5) return false;
		votes.computeIfAbsent(plot, p -> new LinkedHashMap<>()).put(who, stars);
		return true;
	}

	Integer given(UUID who, UUID plot) { return votes.getOrDefault(plot, Map.of()).get(who); }
	int count(UUID plot) { return votes.getOrDefault(plot, Map.of()).size(); }

	/** 0 if nobody has voted. */
	double average(UUID plot) {
		Collection<Integer> all = votes.getOrDefault(plot, Map.of()).values();
		return all.stream().mapToInt(Integer::intValue).average().orElse(0);
	}

	/** Best first. */
	List<UUID> order(Collection<UUID> plots) { return plots.stream().filter(Objects::nonNull).sorted((a, b) -> Double.compare(average(b), average(a))).toList(); }

	/** Whoever has the best average; several if it is the same, none if nobody has voted at all. */
	List<UUID> winners(Collection<UUID> plots) {
		double best = plots.stream().mapToDouble(this::average).max().orElse(0);
		return best <= 0 ? List.of() : plots.stream().filter(p -> average(p) > best - 1e-9).toList();
	}

	static String text(double average) { return String.format(java.util.Locale.ROOT, "%.1f", average); }
}
