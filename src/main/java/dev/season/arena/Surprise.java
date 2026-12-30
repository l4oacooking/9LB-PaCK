package dev.season.arena;

import java.util.List;
import java.util.random.RandomGenerator;

/** The big games that start by themselves: how long it is until the next one, which one it is, and what is said about it. All times in ticks. Knows nothing about Minecraft. */
public final class Surprise {
	/** So long before it starts everybody is told, and the last call. From then on the land is made and nothing else can start. */
	public static final int AHEAD = 5 * 60 * 20, LAST_CALL = 60 * 20;
	/** Play time with enough people between two of them. */
	static final int LEAST = 60 * 60 * 20, MOST = 120 * 60 * 20;
	/** When somebody has started a small game first: about as long as that takes. */
	static final int AGAIN = 10 * 60 * 20;
	/** It is enough to look once per second. */
	static final int STEP = 20;

	/**
	 * What is kept with the world, so that a restart neither begins the waiting again nor ends it.
	 * @param left play time with enough people that is still to come, below 0 = nobody has drawn it yet @param last the game that was announced last @param next the game that was put off and comes first, or nothing
	 */
	record Plan(int left, String last, String next) {
		static final Plan NEW = new Plan(-1, "", "");

		/** So much time has gone by with enough people here. */
		Plan after(int ticks, RandomGenerator random) { return new Plan(Math.max(0, (left < 0 ? draw(random) : left) - ticks), last, next); }
		boolean due() { return left == 0; }
		/** This one is being announced, and the waiting for the one after it begins. */
		Plan announced(String game, RandomGenerator random) { return new Plan(draw(random), game, ""); }
		Plan putOff(String game) { return new Plan(AGAIN, last, game); }

		/** Which one it is now: the one that was put off, or any but the last one if there is another. Null if there is none. */
		String pick(List<String> games, RandomGenerator random) {
			if (games.contains(next)) return next;
			List<String> others = games.stream().filter(g -> !g.equals(last)).toList(), from = others.isEmpty() ? games : others;
			return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
		}
	}

	private Surprise() {}

	static int draw(RandomGenerator random) { return random.nextInt(LEAST, MOST + 1); }

	/** Whether somebody may still start a small game first: not in the last minute, and not when there are already enough people for the big one. So nobody waits longer than a minute for a game that does not take place. */
	public static boolean givesWay(int left, int yes, int min) { return left > LAST_CALL && yes < min; }

	/** Why somebody cannot start a game while this one is announced, or nothing. @param big the game they want costs money */
	static String whyNot(String title, int left, int yes, int min, boolean big) {
		if (big) return title + " starts by itself in " + clock(left) + " and costs nobody anything. Say yes to that one.";
		return givesWay(left, yes, min) ? "" : title + " starts in " + clock(left) + ". Start yours when it is over.";
	}

	/** "4:32" */
	static String clock(int ticks) { int s = (ticks + 19) / 20; return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }
	static String bar(String title, int left) { return title + " in " + clock(left); }
	/** How full the bar is. It moves once per second, like the clock on it. */
	static float full(int left) { return Math.clamp((left + 19) / 20 * 20f / AHEAD, 0, 1); }

	/** "in 5 minutes" */
	static String in(int ticks) { int m = Math.max(1, Math.round(ticks / 1200f)); return "in " + m + (m == 1 ? " minute" : " minutes"); }
	static String first(String title) { return title + " in 5 minutes, be ready!"; }
	/** For a game right where everybody is that somebody has paid for. */
	static String first(String title, String who) { return who + " starts " + title + ": in 5 minutes, right here. Be ready!"; }
	static String again(String title) { return title + " starts a little later: in 5 minutes. Somebody who was needed does not play."; }
	static String lastCall(String title, int yes, int min) {
		int need = min - yes;
		return title + " in 1 minute! " + (need > 0 ? "It needs " + need + (need == 1 ? " more player" : " more players") + ", say yes on your phone." : yes + " of you play.");
	}
	static String putOffFor(String title, String who, String other) { return title + " comes a little later. " + who + " starts " + other + " first."; }
}
