package dev.season.cars;

/** What the wheels stand on: how well they hold, and how much it slows the car down (part of its weight). */
public enum Ground {
	ROAD(1, .012), GRASS(.72, .05), LOOSE(.58, .09), ICE(.16, .008);

	public final double grip, drag;

	Ground(double grip, double drag) { this.grip = grip; this.drag = drag; }
}
