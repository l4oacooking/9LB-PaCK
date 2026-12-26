package dev.season.workers;

/** How hard somebody works, what that costs and how long it takes, both compared with normal. */
public enum Pace {
	SLOW("Slow", 0.8, 1.7), NORMAL("Normal", 1, 1), FAST("Fast", 1.8, 0.5);

	public final String title;
	public final double cost, time;
	Pace(String title, double cost, double time) { this.title = title; this.cost = cost; this.time = time; }
	public static Pace of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
}
