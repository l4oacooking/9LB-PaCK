package dev.season.sleep;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AnswerTest {
	@Test void aNoInManyWays() { for (String s : new String[] { "no", "NO", "Nooooo!!!", "no no no", "n", "nah", "nope", "stop", "STOPPP", "wait", "don't", "no wait", " no ", "keep", "لا", "لاااا" }) assertTrue(Answer.no(s), s); }

	@Test void otherTalkIsNoObjection() { for (String s : new String[] { "", "   ", "?", "5", "yes", "no problem", "no, sleep", "good night", "now", "nobody", "go to sleep", "know", "ok" }) assertFalse(Answer.no(s), s); }
}
