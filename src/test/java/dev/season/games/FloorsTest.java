package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.Floors.Change;
import dev.season.games.Floors.Tile;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class FloorsTest {
	private final Random random = new Random(2);

	@Test void lowerFloorsCatchWhoeverRunsOverTheEdge() {
		Floors f = new Floors(12);
		for (int i = 0; i < 2; i++) { assertTrue(f.radius(i + 1) > f.radius(i)); assertTrue(f.left(i + 1) > f.left(i)); assertTrue(Floors.height(i) > Floors.height(i + 1)); }
		assertEquals(0, Floors.height(2));
	}

	@Test void nothingFallsInTheFirstSeconds() {
		Floors f = new Floors(10);
		Tile t = new Tile(0, 0, 0);
		f.step(t, Floors.GRACE - 1);
		assertEquals(List.of(), f.tick(Floors.GRACE - 1, random));
		for (int i = 0; i < 60; i++) f.tick(Floors.GRACE + i, random);
		assertTrue(f.has(t));
	}

	@Test void cracksTwiceThenFallsOnce() {
		Floors f = new Floors(10);
		Tile t = new Tile(1, 3, -2);
		int at = Floors.GRACE + 7;
		for (int i = 0; i < 40; i++) {
			f.step(t, at + i);
			List<Change> now = f.tick(at + i, random);
			if (i == 0) assertEquals(List.of(new Change(t, 1)), now);
			else if (i == Floors.DELAY / 2) assertEquals(List.of(new Change(t, 2)), now);
			else if (i == Floors.DELAY) { assertEquals(List.of(new Change(t, 3)), now); assertFalse(f.has(t)); }
			else assertEquals(List.of(), now, "tick " + i);
		}
	}

	@Test void standingBetweenTilesTakesAllOfThem() {
		Floors f = new Floors(10);
		assertEquals(1, f.under(0, .5, .5).size());
		assertEquals(4, f.under(0, 1.1, 1.1).size());
		assertEquals(2, f.under(0, 1.1, .5).size());
		assertEquals(List.of(new Tile(0, -1, -1)), f.under(0, -.5, -.5));
		assertEquals(List.of(), f.under(0, 200, 0));
	}

	@Test void knowsWhichFloorSomebodyIsOn() {
		assertEquals(0, Floors.floorAt(Floors.height(0) + 1));
		assertEquals(2, Floors.floorAt(1));
		assertEquals(-1, Floors.floorAt(Floors.height(0) + 1.9), "in the air");
		assertEquals(-1, Floors.floorAt(-5));
	}

	@Test void waitingDoesNotHelpForever() {
		Floors f = new Floors(10);
		int time = Floors.ROT;
		int before = f.left(0) + f.left(1) + f.left(2);
		for (; time < Floors.ROT + 200; time++) f.tick(time, random);
		int slow = before - f.left(0) - f.left(1) - f.left(2);
		assertTrue(slow > 0 && slow < 40, slow + " in the first ten seconds");
		// Everybody has to be down before the tournament ends by itself.
		for (; time < FallingFloor.MINUTES * 1200; time++) f.tick(time, random);
		assertEquals(0, f.left(0) + f.left(1) + f.left(2));
	}
}
