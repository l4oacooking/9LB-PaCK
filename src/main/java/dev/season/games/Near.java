package dev.season.games;

/** Distances in words, for whoever is hunted: how close, but neither how many blocks nor from where. */
public final class Near {
	private Near() {}

	public static String words(double blocks) {
		if (blocks < 12) return "right here";
		if (blocks < 30) return "very close";
		if (blocks < 70) return "close";
		return blocks < 140 ? "far" : "very far";
	}

	/** Ticks between two heartbeats for somebody who is being looked for, 0 = too far away to feel it. The closer, the faster. */
	public static int heartbeat(double blocks) { return blocks > 24 ? 0 : blocks < 6 ? 10 : blocks < 14 ? 18 : 30; }

	/** 95 seconds become "1:35". */
	public static String clock(int ticks) { int s = Math.max(0, (ticks + 19) / 20); return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }
}
