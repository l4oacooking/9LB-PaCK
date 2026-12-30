package dev.season.games;

import java.util.Collection;
import java.util.List;
import java.util.Random;

/**
 * Who has which squares of a bingo card, and whether that decides it. A side is one player or a team.
 * In bingo everybody can get every square and the first full line wins. In lockout a square belongs to whoever is first, lines are nothing, and most squares win.
 */
public final class Squares<S> {
	private final Finds<S> finds;
	private final boolean lockout;

	public Squares(Collection<S> sides, boolean lockout) {
		finds = new Finds<>(sides, BingoCard.SIZE);
		this.lockout = lockout;
	}

	public boolean has(S side, int square) { return finds.has(side, square); }
	public int count(S side) { return finds.count(side); }
	/** Whether this side can still get it. */
	public boolean open(S side, int square) { return !has(side, square) && !(lockout && taken(square)); }
	private boolean taken(int square) { return finds.standings().stream().anyMatch(s -> has(s, square)); }
	/** How many squares nobody has. */
	public int free() { int n = 0; for (int i = 0; i < BingoCard.SIZE; i++) if (!taken(i)) n++; return n; }

	/** These have the thing in the same moment. Returns who gets the square: all of them, or in lockout only one, whoever has fewer squares and otherwise by chance. */
	public List<S> take(int square, Collection<S> have, int time, Random random) {
		List<S> can = have.stream().filter(s -> open(s, square)).toList();
		if (lockout && can.size() > 1) {
			int least = can.stream().mapToInt(this::count).min().orElse(0);
			List<S> behind = can.stream().filter(s -> count(s) == least).toList();
			can = List.of(behind.get(random.nextInt(behind.size())));
		}
		return can.stream().filter(s -> finds.tick(s, square, time)).toList();
	}

	/** How many squares they have in their best line. */
	public int longest(S side) {
		int most = 0;
		for (int line : BingoCard.LINES) most = Math.max(most, Integer.bitCount(line & (int) finds.ticks(side)));
		return most;
	}

	/** Who has won, or nobody while it goes on. Two if both filled a line in the same moment. */
	public List<S> winners() {
		if (!lockout) return finds.standings().stream().filter(s -> longest(s) == BingoCard.SIDE).toList();
		int free = free();
		if (free == 0) return best();
		List<S> order = finds.standings();
		return !order.isEmpty() && safe(order.getFirst(), count(order.getFirst()), free) ? List.of(order.getFirst()) : List.of();
	}
	/** Nobody can catch up any more. Whoever only gets as many is later, and with the same number the earlier one wins. */
	private boolean safe(S side, int squares, int free) { return finds.standings().stream().allMatch(o -> o.equals(side) || count(o) + free <= squares); }

	/** One square more and they win. */
	public boolean oneAway(S side) { return lockout ? free() > 0 && winners().isEmpty() && safe(side, count(side) + 1, free() - 1) : longest(side) == BingoCard.SIDE - 1; }

	/** Most squares first; with the same number, whoever got there earlier. */
	public List<S> standings() { return finds.standings(); }
	/** Who wins when time is up; nobody if nobody has anything. */
	public List<S> best() { return finds.best(); }
	/** They went home. In lockout their squares are open again. */
	public void left(S side) { finds.left(side); }
}
