package dev.season.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The time in which everybody decides whether to play: a minute, or the five minutes before a game that starts by itself. */
final class Lobby {
	static final int TICKS = 60 * 20;
	/** Left when everybody has answered, so that nobody is moved while still clicking. */
	private static final int SHORT = 2 * 20;

	enum Now { WAIT, GO, NOBODY, /** The one who pays for it does not want to any more. */ WITHDRAWN }

	final Game game;
	/** Null if it starts by itself. */
	final UUID starter;
	final Game.Field field;
	final boolean own;
	/** What everybody pays to play, and what the starter has paid. */
	final long fee, cost;
	/** How long everybody has to decide. */
	final int whole;
	private final Map<UUID, Boolean> answers = new LinkedHashMap<>();
	private int left;

	Lobby(Game game, UUID starter, Game.Field field, boolean own, long fee) {
		this.game = game;
		this.starter = starter;
		this.field = field;
		this.own = own;
		this.fee = fee;
		cost = starter == null ? 0 : game.cost();
		left = whole = starter == null ? Surprise.AHEAD : TICKS;
		if (starter != null) answers.put(starter, true);
	}

	/** One that starts by itself: nobody pays, and everybody gets the same, because nobody could get ready for it. */
	static Lobby byItself(Game game) { return new Lobby(game, null, game.field(), game.items() == Game.Items.OWN, 0); }
	boolean byItself() { return starter == null; }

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
		if (cost > 0 && !in(starter)) return Now.WITHDRAWN;
		boolean all = answers.keySet().containsAll(online), enough = in().size() >= game.minPlayers();
		// It was said when it starts, so it does not start earlier. It only ends earlier when everybody has said no.
		if (all && (byItself() ? in().isEmpty() : !enough)) return Now.NOBODY;
		if (all && !byItself()) left = Math.min(left, SHORT);
		if (--left > 0) return Now.WAIT;
		return enough ? Now.GO : Now.NOBODY;
	}
}
