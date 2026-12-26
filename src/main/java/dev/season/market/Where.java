package dev.season.market;

/** Says where something is, in words. South is +z and east is +x, as in the game. */
public final class Where {
	private static final String[] SIDES = { "south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east" };

	private static final String HERE = "right here";

	private Where() {}

	/** The way one has to look, in the game's degrees: 0 = south, 90 = west. */
	public static double yaw(double dx, double dz) { return Math.toDegrees(Math.atan2(-dx, dz)); }

	/** "120 blocks", for narrow lists. */
	public static String far(double dx, double dz) {
		double far = Math.hypot(dx, dz);
		return far < 6 ? HERE : String.format(java.util.Locale.ROOT, "%,d", far < 100 ? Math.round(far) : Math.round(far / 10) * 10) + " blocks";
	}

	/** "120 blocks north-east", "right here". */
	public static String text(double dx, double dz) {
		String far = far(dx, dz);
		return far.equals(HERE) ? HERE : far + " " + SIDES[Math.floorMod((int) Math.round(yaw(dx, dz) / 45), 8)];
	}
}
