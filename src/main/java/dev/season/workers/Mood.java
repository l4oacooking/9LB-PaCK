package dev.season.workers;

/** What the face shows. */
public enum Mood {
	HAPPY("in a good mood"), CALM("listening"), ANNOYED("getting annoyed"), ANGRY("angry");

	public final String words;
	Mood(String words) { this.words = words; }
	public String look() { return name().toLowerCase(java.util.Locale.ROOT); }
	public static Mood of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
}
