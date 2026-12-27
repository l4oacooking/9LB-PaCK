package dev.season.client.ui;

/**
 * Who draws at the top middle of the screen while playing. Whatever belongs there for longer says how far down it reaches, in every frame it is drawn: {@link #take}.
 * Everything else starts below {@link #taken} or stays away. The number is the one of the last frame, so the order of drawing does not matter.
 * Minecraft's own bars, like those of bosses, go below what has taken the place; see {@link #bars(int)}.
 */
public final class TopEdge {
	private static int last, now, lastBars, nowBars;

	private TopEdge() {}

	/** Called by the core at the start of every frame. */
	public static void frame() { last = now; now = 0; lastBars = nowBars; nowBars = 0; }
	public static void take(int bottom) { now = Math.max(now, bottom); }
	/** How many pixels from the top are in use. */
	public static int taken() { return Math.max(last, lastBars); }

	/** The same as {@link #take} for Minecraft's own bars. They can stay for minutes, so nobody hides because of them: what else belongs at the top moves down below them. */
	public static void bars(int bottom) { nowBars = Math.max(nowBars, bottom); }
	/** How far down they reach, 0 = there are none. */
	public static int bars() { return lastBars; }
	/** Like {@link #taken}, but without the bars. */
	public static int others() { return last; }
}
