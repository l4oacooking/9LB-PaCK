package dev.season.museum;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WordsTest {
	@Test void ways() {
		assertEquals("north", Words.way(0, -10));
		assertEquals("east", Words.way(10, 0));
		assertEquals("south-west", Words.way(-10, 10));
		assertEquals("north", Words.way(1, -10), "nearly north");
		assertEquals("", Words.way(0, 0));
	}

	@Test void blocks() {
		assertEquals("12 blocks north", Words.blocks(0, -12));
		assertEquals("1 block east", Words.blocks(1, 0));
		assertEquals("right here", Words.blocks(0, 0));
	}

	@Test void aMapGivesNoNumbers() {
		for (int far : new int[] { 0, 59, 60, 249, 250, 700, 1799, 1800, 5000, 100_000 }) assertFalse(Words.walk(far, 0).matches(".*\\d.*"), Words.walk(far, 0));
		assertEquals("In the middle of the town", Words.walk(30, 30));
		assertEquals("A short walk east of the town", Words.walk(100, 0));
		assertEquals("Many days south of the town", Words.walk(0, 9000));
	}

	@Test void depths() {
		assertEquals("It stands in the open", Words.depth(0));
		assertEquals("It stands in the open", Words.depth(-3));
		assertEquals("Just below the grass", Words.depth(1));
		assertEquals("A few spades deep", Words.depth(8));
		assertEquals("Deep in the ground", Words.depth(9));
		assertEquals("Deeper than anybody likes to go", Words.depth(120));
	}

	@Test void underWater() {
		assertEquals("On the bottom of the water", Words.sunk(0));
		assertEquals("On the bottom of the water", Words.sunk(-1));
		assertEquals("In the mud below the water", Words.sunk(1));
		assertEquals("Deep below the bottom of the water", Words.sunk(6));
	}

	@Test void tidyTexts() {
		assertEquals("Old Tom's gold", Words.tidy("  Old   Tom's\tgold ", 40, false));
		assertEquals("one two", Words.tidy("one\ntwo", 40, false), "a title has one line");
		assertEquals("one\ntwo", Words.tidy("one\ntwo\n\n", 40, true));
		assertEquals("one\n\ntwo", Words.tidy("one\n\n\n\n\ntwo", 40, true));
		assertEquals("abc", Words.tidy("abcdef", 3, false));
		assertEquals("cred", Words.tidy("\u00a7c\u0007red", 40, false), "no colours and no bells");
		assertEquals("", Words.tidy(" \n\t ", 40, true));
		assertEquals("\u0643\u0646\u0632", Words.tidy("\u0643\u0646\u0632", 40, false));
		assertEquals("\ud83d\ude00", Words.tidy("\ud83d\ude00\ud83d\ude00", 1, false), "a sign of two halves is not cut in the middle");
	}
}
