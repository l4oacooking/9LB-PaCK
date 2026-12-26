package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BearingTest {
	@Test void straightAheadIsZero() {
		// Minecraft: yaw 0 looks south (+z), 90 west (-x), 180 north, -90 east.
		assertEquals(0, Bearing.turn(0, 0, 0, 0, 10), 1e-6);
		assertEquals(0, Bearing.turn(0, 0, 90, -10, 0), 1e-6);
		assertEquals(0, Bearing.turn(5, 5, -90, 15, 5), 1e-6);
	}

	@Test void rightIsPositive() {
		// Whoever looks south has the west on the right.
		assertEquals(90, Bearing.turn(0, 0, 0, -10, 0), 1e-6);
		assertEquals(-90, Bearing.turn(0, 0, 0, 10, 0), 1e-6);
		assertEquals(90, Bearing.turn(0, 0, 720, -10, 0), 1e-6, "after two turns on the spot");
		assertEquals(20, Bearing.turn(0, 0, 170, -Math.sin(Math.toRadians(190)) * 10, Math.cos(Math.toRadians(190)) * 10), 1e-6, "across the seam at north");
	}

	@Test void staysInsideHalfATurn() { for (int d = -2000; d < 2000; d += 7) { double w = Bearing.wrap(d); assertTrue(w >= -180 && w < 180); assertEquals(0, Math.IEEEremainder(w - d, 360), 1e-6); } }

	@Test void names() {
		assertEquals("north", Bearing.name(0, 0, 0, -100));
		assertEquals("south", Bearing.name(0, 0, 0, 100));
		assertEquals("east", Bearing.name(0, 0, 100, 0));
		assertEquals("west", Bearing.name(0, 0, -100, 0));
		assertEquals("north-east", Bearing.name(0, 0, 100, -100));
		assertEquals("south-west", Bearing.name(0, 0, -100, 100));
	}
}
