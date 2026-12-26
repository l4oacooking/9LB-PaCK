package dev.season.market;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WhereTest {
	@Test void sides() {
		assertEquals("50 blocks north", Where.text(0, -50));
		assertEquals("50 blocks south", Where.text(1, 50));
		assertEquals("50 blocks east", Where.text(50, 0));
		assertEquals("50 blocks west", Where.text(-50, -1));
		assertEquals("70 blocks north-east", Where.text(50, -49.5));
		assertEquals("70 blocks south-west", Where.text(-50, 49.5));
		assertEquals("1,230 blocks north", Where.text(0, -1234));
		assertEquals("right here", Where.text(2, -3));
		assertEquals("70 blocks", Where.far(50, -49.5));
		assertEquals("right here", Where.far(0, 0));
	}
}
