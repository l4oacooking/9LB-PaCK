package dev.season.games;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The last one standing wins. Those who fall in the very same moment share it. */
public final class Last<P> {
	private final Set<P> standing;

	public Last(Collection<P> players) { standing = new LinkedHashSet<>(players); }

	public Set<P> standing() { return standing; }

	/** All of these fell at once. Returns the winners if that ends it, else nobody. */
	public List<P> fell(Collection<P> who) {
		List<P> now = who.stream().filter(standing::remove).toList();
		return standing.size() == 1 ? List.copyOf(standing) : standing.isEmpty() ? now : List.of();
	}
}
