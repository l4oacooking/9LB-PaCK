package dev.season.contests;

import java.util.List;

/** What people type, made safe, and lists of names. */
public final class Words {
	public static final int TITLE = 32, CATEGORY = 28, LINE = 60;

	private Words() {}

	/** One line without control characters and colour codes, at most this many letters. */
	public static String clean(String s, int most) {
		s = s.replaceAll("[\\p{Cntrl}\u00a7\u2028\u2029]", " ").strip().replaceAll(" {2,}", " ");
		return s.codePointCount(0, s.length()) > most ? s.substring(0, s.offsetByCodePoints(0, most)).strip() : s;
	}

	/** "Alex", "Alex and Sam", "Alex, Sam and Kim". */
	public static String join(List<String> names) {
		int n = names.size();
		return n == 0 ? "" : n == 1 ? names.getFirst() : String.join(", ", names.subList(0, n - 1)) + " and " + names.getLast();
	}

	/** "1 song", "3 songs". */
	public static String many(int n, String one) { return n + " " + one + (n == 1 ? "" : "s"); }

	/** 1st, 2nd, 3rd, 4th, 11th, 21st. */
	public static String nth(int n) {
		int t = n % 100, o = n % 10;
		return n + (t >= 11 && t <= 13 ? "th" : o == 1 ? "st" : o == 2 ? "nd" : o == 3 ? "rd" : "th");
	}
}
