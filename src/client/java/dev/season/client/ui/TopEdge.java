package dev.season.client.ui;

/**
 * Who draws at the top middle of the screen while playing. Whatever belongs there for longer says how far down it reaches, in every frame it is drawn: {@link #take}.
 * Everything else starts below {@link #taken} or stays away. The number is the one of the last frame, so the order of drawing does not matter.
 */
public final class TopEdge {
	private static int last, now;

	private TopEdge() {}

	/** Called by the core at the start of every frame. */
	public static void frame() { last = now; now = 0; }
	public static void take(int bottom) { now = Math.max(now, bottom); }
	/** How many pixels from the top are in use. */
	public static int taken() { return last; }
}
