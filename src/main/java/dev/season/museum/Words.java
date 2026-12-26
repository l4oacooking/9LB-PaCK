package dev.season.museum;

/** Small texts that are worked out: how deep, how far, in which direction. Without Minecraft, so that it can be tested. */
public final class Words {
	private static final String[] WAYS = { "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west" };

	private Words() {}

	/** Which way a place lies, seen from another one. Empty if it is the same place. */
	public static String way(double dx, double dz) { return Math.hypot(dx, dz) < 1 ? "" : WAYS[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45), 8)]; }

	/** For the plate and the app: "12 blocks north-east". */
	public static String blocks(double dx, double dz) { long far = Math.round(Math.hypot(dx, dz)); return far < 1 ? "right here" : far + (far == 1 ? " block " : " blocks ") + way(dx, dz); }

	/** How far the treasure is from the town. A map never gives numbers. */
	public static String walk(double dx, double dz) {
		double far = Math.hypot(dx, dz);
		if (far < 60) return "In the middle of the town";
		return (far < 250 ? "A short walk " : far < 700 ? "A good walk " : far < 1800 ? "A long way " : far < 5000 ? "Half a day " : "Many days ") + way(dx, dz) + " of the town";
	}

	/** @param below blocks between the grass and the lid */
	public static String depth(int below) {
		return below <= 0 ? "It stands in the open" : below <= 3 ? "Just below the grass" : below <= 8 ? "A few spades deep" : below <= 20 ? "Deep in the ground" : below <= 50 ? "Down where the caves are" : "Deeper than anybody likes to go";
	}

	/** The same for a chest under a lake or the sea. @param below blocks between the bottom of the water and the lid */
	public static String sunk(int below) { return below <= 0 ? "On the bottom of the water" : below <= 5 ? "In the mud below the water" : "Deep below the bottom of the water"; }

	/** Only for whoever hid it. */
	public static String spot(int x, int y, int z) { return x + ", " + y + ", " + z; }

	/** What somebody typed, without line breaks at the ends, odd signs and what is too much. */
	public static String tidy(String typed, int most, boolean lines) {
		StringBuilder out = new StringBuilder();
		int n = 0;
		for (int c : typed.strip().codePoints().toArray()) {
			boolean space = Character.isWhitespace(c) && !(lines && c == '\n');
			if (c != '\n' && !space && (Character.isISOControl(c) || c == 0xa7) || c == '\n' && !lines || n >= most) { if (c == '\n' && n < most) { out.append(' '); n++; } continue; }
			// One space is enough, and one empty line.
			if (space && !out.isEmpty() && Character.isWhitespace(out.charAt(out.length() - 1)) || c == '\n' && out.toString().endsWith("\n\n")) continue;
			out.appendCodePoint(space ? ' ' : c);
			n++;
		}
		return out.toString().strip();
	}
}
