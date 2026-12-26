package dev.season.missions;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WordsTest {
	@Test void knowsCompliments() {
		for (String s : new String[] { "You are the BEST!", "nice house", "i\nlove\nyour roof", "Sam = legend", "بيتك جميل", "أنت الأفضل", "حلوة" }) assertTrue(Words.compliment(s), s);
	}

	@Test void otherTextsAreNone() {
		for (String s : new String[] { "", "   ", "Sam was here", "Iron: 5$", "keep out", "bestow", "unlikely" }) assertFalse(Words.compliment(s), s);
	}

	@Test void turnedAroundIsNoCompliment() {
		for (String s : new String[] { "not nice", "your house isn't pretty", "the best trash", "مش حلو" }) assertFalse(Words.compliment(s), s);
	}

	@Test void namesAreOneCleanLine() {
		assertEquals("The Duck House", Words.clean("  The\n Duck\t\u00a7  House ", 24));
		assertEquals("abc", Words.clean("abcdef", 3));
		assertEquals("", Words.clean(" \n ", 24));
		assertEquals("\ud83e\udd86\ud83e\udd86", Words.clean("\ud83e\udd86\ud83e\udd86\ud83e\udd86", 2), "never half a sign");
	}
}
