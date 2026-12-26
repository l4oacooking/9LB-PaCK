package dev.season.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Draws who is hunted and who seeks. */
public final class Roles {
	private Roles() {}

	public static int runners(int players) { return players >= 6 ? 2 : 1; }
	public static int seekers(int players) { return players >= 5 ? 2 : 1; }

	/**
	 * The ones who get the special job. Whoever had it last time is only drawn again if there is nobody else, so that it goes round.
	 * At least one player is always left for the other side.
	 */
	public static <P> Set<P> draw(List<P> players, int count, Set<P> lastTime, Random random) {
		List<P> order = new ArrayList<>(players);
		Collections.shuffle(order, random);
		order.sort((a, b) -> Boolean.compare(lastTime.contains(a), lastTime.contains(b)));
		return new LinkedHashSet<>(order.subList(0, Math.clamp(count, 0, Math.max(0, players.size() - 1))));
	}
}
