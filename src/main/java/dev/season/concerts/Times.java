package dev.season.concerts;

/** Countdowns. Ticks are those of {@code Clock}: 1 game day = 20 minutes of play = 24 game hours. */
public final class Times {
	public static final long SECOND = 20, MINUTE = 60 * SECOND, DAY = 20 * MINUTE, HOUR = DAY / 24;
	/** Nobody remembers a concert that is further away. */
	public static final int MOST_DAYS = 60;

	private Times() {}

	/** "2 days 5 h", "18 min", "4:09", "now". */
	public static String until(long ticks) {
		if (ticks <= 0) return "now";
		if (ticks >= DAY) {
			long days = ticks / DAY, hours = ticks % DAY / HOUR;
			return days + (days == 1 ? " day" : " days") + (hours > 0 ? " " + hours + " h" : "");
		}
		long seconds = (ticks + SECOND - 1) / SECOND;
		return seconds >= 600 ? seconds / 60 + " min" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}

	/** How long that takes on a real clock: "50 s", "12 min", "1 h 40 min". */
	public static String real(long ticks) {
		long s = Math.max(0, ticks) / SECOND;
		if (s < 60) return s + " s";
		if (s < 3600) return (s + 30) / 60 + " min";
		long min = (s + 30) / 60;
		return min / 60 + " h" + (min % 60 > 0 ? " " + min % 60 + " min" : "");
	}
}
