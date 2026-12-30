package dev.season.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The time in which everybody decides whether to play: a minute, or the five minutes before a game that starts by itself or that is played right where everybody is. */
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
	/** Right where everybody is: whoever is on the server is in without a word, until they say no. */
	private final boolean here;
	/** Only for those games: who is on the server, and whom the others are after. */
	private List<UUID> online = List.of();
	private Set<UUID> drawn = Set.of();
	/** Only for those games: whoever has paid does not want to any more. A broken connection is no reason to end what everybody is getting ready for, and neither is not wanting to be hunted. */
	private boolean calledOff;

	Lobby(Game game, UUID starter, Game.Field field, boolean own, long fee) {
		this.game = game;
		this.starter = starter;
		this.field = field;
		this.own = own;
		this.fee = fee;
		cost = starter == null ? 0 : game.cost();
		here = field == Game.Field.HERE;
		left = whole = starter == null || here ? Surprise.AHEAD : TICKS;
		if (starter != null) answers.put(starter, true);
	}

	/** One that starts by itself: nobody pays, and everybody gets the same, because nobody could get ready for it. */
	static Lobby byItself(Game game) { return new Lobby(game, null, game.field(), game.items() == Game.Items.OWN, 0); }
	boolean byItself() { return starter == null; }
	/** Everybody was told five minutes before when it starts, so it starts then and not earlier. */
	boolean announced() { return here || byItself(); }
	boolean here() { return here; }

	/** For a game right where everybody is, at the moment it is announced: who is here, and who is drawn. */
	void begin(Collection<UUID> online) {
		this.online = List.copyOf(online);
		draw();
	}
	/** Whom everybody else is after. */
	Set<UUID> drawn() { return drawn; }
	/** Whoever is drawn has to play. If one of them does not, somebody else is drawn in time, or as soon as there are enough people again. Returns whether somebody new is drawn. */
	private boolean draw() {
		List<UUID> in = in();
		Set<UUID> still = new LinkedHashSet<>(drawn);
		still.retainAll(in);
		if (!drawn.isEmpty() && still.size() == drawn.size()) return false;
		drawn = in.size() < game.minPlayers() ? still : Set.copyOf(game.draw(in, still));
		return !still.containsAll(drawn);
	}

	/** False if that is what they had said already. */
	boolean answer(UUID who, boolean yes) {
		boolean was = in(who);
		if (who.equals(starter)) calledOff = !yes && !drawn.contains(who);
		return !Boolean.valueOf(yes).equals(answers.put(who, yes)) && (!here || was != yes);
	}
	/** Left the server. Whoever does not want to be hunted is not asked again when they come back. */
	boolean gone(UUID who) { return here ? online.contains(who) : answers.remove(who) != null; }
	boolean answered(UUID who) { return here || answers.containsKey(who); }
	boolean in(UUID who) { return here ? online.contains(who) && !Boolean.FALSE.equals(answers.get(who)) : Boolean.TRUE.equals(answers.get(who)); }
	/** Everybody who wants to play, in the order they said so. */
	List<UUID> in() {
		if (here) return online.stream().filter(this::in).toList();
		List<UUID> yes = new ArrayList<>();
		answers.forEach((who, a) -> { if (a) yes.add(who); });
		return yes;
	}
	int left() { return left; }

	/** Once per tick. @param online who is on the server now */
	Now tick(Collection<UUID> online) {
		if (here) return tickHere(online);
		answers.keySet().retainAll(online);
		if (cost > 0 && !in(starter)) return Now.WITHDRAWN;
		boolean all = answers.keySet().containsAll(online), enough = in().size() >= game.minPlayers();
		// It was said when it starts, so it does not start earlier. It only ends earlier when everybody has said no.
		if (all && (byItself() ? in().isEmpty() : !enough)) return Now.NOBODY;
		if (all && !byItself()) left = Math.min(left, SHORT);
		if (--left > 0) return Now.WAIT;
		return enough ? Now.GO : Now.NOBODY;
	}
	private Now tickHere(Collection<UUID> online) {
		this.online = List.copyOf(online);
		if (cost > 0 && calledOff) return Now.WITHDRAWN;
		if (in().isEmpty()) return Now.NOBODY;
		// Nobody is hunted without the five minutes to run.
		if (draw()) left = whole;
		if (--left > 0) return Now.WAIT;
		return in().size() >= game.minPlayers() ? Now.GO : Now.NOBODY;
	}
}
