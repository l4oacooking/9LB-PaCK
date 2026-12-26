package dev.season.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The minute in which everybody decides whether to play. */
final class Lobby {
	static final int TICKS = 60 * 20;
	/** Left when everybody has answered, so that nobody is moved while still clicking. */
	private static final int SHORT = 2 * 20;

	enum Now { WAIT, GO, NOBODY }

	final Game game;
	final UUID starter;
	final Game.Field field;
	final boolean own;
	/** What everybody pays to play. */
	final long fee;
	private final Map<UUID, Boolean> answers = new LinkedHashMap<>();
	private int left = TICKS;

	Lobby(Game game, UUID starter, Game.Field field, boolean own, long fee) {
		this.game = game;
		this.starter = starter;
		this.field = field;
		this.own = own;
		this.fee = fee;
		answers.put(starter, true);
	}

	/** False if that is what they had said already. */
	boolean answer(UUID who, boolean yes) { return !Boolean.valueOf(yes).equals(answers.put(who, yes)); }
	/** Left the server. */
	boolean gone(UUID who) { return answers.remove(who) != null; }
	boolean answered(UUID who) { return answers.containsKey(who); }
	boolean in(UUID who) { return Boolean.TRUE.equals(answers.get(who)); }
	/** Everybody who wants to play, in the order they said so. */
	List<UUID> in() {
		List<UUID> yes = new ArrayList<>();
		answers.forEach((who, a) -> { if (a) yes.add(who); });
		return yes;
	}
	int left() { return left; }

	/** Once per tick. @param online who is on the server now */
	Now tick(Collection<UUID> online) {
		answers.keySet().retainAll(online);
		boolean all = answers.keySet().containsAll(online), enough = in().size() >= game.minPlayers();
		if (all && !enough) return Now.NOBODY;
		if (all) left = Math.min(left, SHORT);
		if (--left > 0) return Now.WAIT;
		return enough ? Now.GO : Now.NOBODY;
	}
}
