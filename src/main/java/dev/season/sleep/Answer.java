package dev.season.sleep;

import java.util.Locale;
import java.util.Set;

/** What counts as a no while the night is about to be skipped. There are only 5 seconds, so short words and sloppy typing are fine. */
final class Answer {
	/** Every letter only once in a row, as in the text it is compared with: "kep" is "keep". */
	private static final Set<String> NO = Set.of("no", "n", "nah", "nope", "stop", "wait", "dont", "kep", "la", "لا");

	private Answer() {}

	/** Only if nothing else is said: "no problem" and "no, sleep" are no objection. */
	static boolean no(String text) {
		// "Nooo!!" is "no", "don't" is "dont".
		String plain = text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\s]", "").replaceAll("(.)\\1+", "$1").strip();
		if (plain.isEmpty()) return false;
		for (String word : plain.split("\\s+")) if (!NO.contains(word)) return false;
		return true;
	}
}
