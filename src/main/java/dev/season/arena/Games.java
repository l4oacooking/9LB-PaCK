package dev.season.arena;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** All kinds of tournaments. */
public final class Games {
	private static final Map<String, Game> ALL = new LinkedHashMap<>();
	private Games() {}
	public static void add(Game game) { if (ALL.putIfAbsent(game.id(), game) != null) throw new IllegalStateException("Two games are called " + game.id()); }
	public static Collection<Game> all() { return ALL.values(); }
	public static Game get(String id) { return ALL.get(id); }
}
