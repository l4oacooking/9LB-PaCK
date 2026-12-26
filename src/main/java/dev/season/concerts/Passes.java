package dev.season.concerts;

/**
 * Who may walk through a ticket gate, worked out from where they stand. {@code d} is how far somebody stands in front of the middle of the gate,
 * in blocks: above 0 outside, where one pays, below 0 inside. No Minecraft in here.
 */
public final class Passes {
	/** Half the thickness of the barrier. */
	public static final double THICK = 1 / 16.0;
	/** Rounding while somebody leans against the barrier must not open it. */
	private static final double EDGE = .01;

	private Passes() {}

	/**
	 * Whether the barrier is open for somebody. From inside everybody may leave, or a club would be a prison. Whoever is already in the barrier may go on.
	 * @param half half of how wide they are
	 */
	public static boolean open(boolean free, boolean paid, double d, double half) { return free || paid || d < half + THICK - EDGE; }

	/** What is remembered about somebody with a paid pass: 0 = not in the gate, 1 = came from outside, -1 = came from inside. */
	public static final int AWAY = 0, FROM_OUTSIDE = 1, FROM_INSIDE = -1, THROUGH = 2;

	/** Whether a place is in the gap between the two cases. {@code side} is how far beside the middle, {@code up} how far above the foot. */
	public static boolean in(double d, double side, double up) { return Math.abs(d) < .8 && Math.abs(side) < .5 && up > -.6 && up < 2; }

	/**
	 * Whether the straight way between two places, each {@code {d, side, up}}, goes through the gap. Somebody fast, or anybody on a slow server, is in front of the gate in one tick
	 * and behind it in the next. Walking past beside it does not count.
	 */
	public static boolean crossed(double[] was, double[] now) {
		if (was[0] > 0 == now[0] > 0) return false;
		double t = was[0] / (was[0] - now[0]), side = was[1] + (now[1] - was[1]) * t, up = was[2] + (now[2] - was[2]) * t;
		return Math.abs(side) < .75 && up > -.6 && up < 2;
	}

	/**
	 * One tick later. {@link #THROUGH} means they went in and the pass is used up. Turning around in the gate uses nothing.
	 * @param crossed whether they came from the other side since the last tick, see {@link #crossed}
	 */
	public static int step(int before, boolean inGate, boolean crossed, double d) {
		int from = before != AWAY ? before : !inGate && !crossed ? AWAY : d > 0 != crossed ? FROM_OUTSIDE : FROM_INSIDE;
		return inGate ? from : from == FROM_OUTSIDE && d < 0 ? THROUGH : AWAY;
	}
}
