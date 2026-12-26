package dev.season.events;

/** Where something is, seen from a player. */
public final class Bearing {
	private static final String[] NAMES = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};

	private Bearing() {}

	/** Degrees the player has to turn to look there: 0 = straight ahead, 90 = to the right, -90 = to the left. {@code yaw} is Minecraft's, 0 = south, growing to the right. */
	public static double turn(double x, double z, double yaw, double toX, double toZ) { return wrap(Math.toDegrees(Math.atan2(x - toX, toZ - z)) - yaw); }

	public static double wrap(double degrees) { double d = degrees % 360; return d >= 180 ? d - 360 : d < -180 ? d + 360 : d; }

	/** "north-east". */
	public static String name(double x, double z, double toX, double toZ) { return NAMES[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x - toX, toZ - z)) / 45), 8)]; }
}
