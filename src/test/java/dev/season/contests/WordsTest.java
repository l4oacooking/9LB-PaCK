package dev.season.contests;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class WordsTest {
	@Test void oneSafeLine() {
		assertEquals("a b c", Words.clean("  a\nb \u00a7  c ", 60));
		assertEquals("abc", Words.clean("abcdef", 3));
		assertEquals("", Words.clean("\n\t", 5));
	}
	@Test void neverCutsALetterInHalf() { assertEquals("\ud83c\udfa4\ud83c\udfa4", Words.clean("\ud83c\udfa4\ud83c\udfa4\ud83c\udfa4", 2)); }
	@Test void names() {
		assertEquals("", Words.join(List.of()));
		assertEquals("Alex", Words.join(List.of("Alex")));
		assertEquals("Alex, Sam and Kim", Words.join(List.of("Alex", "Sam", "Kim")));
	}
	@Test void numbers() {
		assertEquals("1st 2nd 3rd 4th 11th 12th 13th 21st 112th", String.join(" ", java.util.stream.IntStream.of(1, 2, 3, 4, 11, 12, 13, 21, 112).mapToObj(Words::nth).toList()));
		assertEquals("1 song, 2 songs", Words.many(1, "song") + ", " + Words.many(2, "song"));
	}
}
