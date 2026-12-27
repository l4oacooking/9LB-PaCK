package dev.season.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.market.Fit.Box;
import dev.season.market.Fit.On;
import org.junit.jupiter.api.Test;

class FitTest {
	/** A picture of 16 x 16 pixels, a block as in an item frame, a carpet, a rocket that only fills part of its picture. */
	private static final Box SPRITE = new Box(-.5, -.5, -.03125, .5, .5, .03125), BLOCK = new Box(-.25, -.25, -.25, .25, .25, .25), CARPET = new Box(-.25, -.25, -.25, .25, -.22, .25), ROCKET = new Box(-.1875, -.4375, -.03125, .25, .5, .03125);
	private static final Box NUGGET = new Box(-.1, -.15, -.03125, .2, .1, .03125);

	private static void inside(Box b) {
		assertTrue(b.x0() >= 0 && b.y0() >= 0 && b.z0() >= 0 && b.x1() <= 1 && b.y1() <= 1 && b.z1() <= 1, "" + b);
	}

	@Test void itIsAsLargeAsInAnItemFrameOrABitLarger() {
		assertEquals(.62, Fit.of(SPRITE, SPRITE, On.FLOOR, 0).box().high(), 1e-9);
		assertEquals(.5, Fit.of(BLOCK, BLOCK, On.FLOOR, 0).box().high(), 1e-9);
		double nugget = Fit.of(NUGGET, SPRITE, On.FLOOR, 0).box().widest();
		assertEquals(.32, nugget, 1e-9, "small things stay smaller, but not tiny");
		Box huge = new Box(-1, -2, -.5, 1, 2, .5);
		assertEquals(.62, Fit.of(huge, huge, On.FLOOR, 0).box().widest(), 1e-9);
	}

	@Test void whatIsSeenStandsOnTheGroundInTheMiddle() {
		for (Box b : new Box[] { SPRITE, BLOCK, CARPET, NUGGET }) {
			Box on = Fit.of(b, b, On.FLOOR, 0).box();
			assertEquals(.002, on.y0(), 1e-9);
			assertEquals(0, on.x0() + on.x1(), 1e-9);
			assertEquals(0, on.z0() + on.z1(), 1e-9);
		}
		assertEquals(.002, Fit.of(ROCKET, SPRITE, On.FLOOR, 0).box().y0(), 1e-9, "and does not float by the empty pixels below it");
	}

	@Test void atAWallItsBackIsAtTheWall() {
		for (Box b : new Box[] { SPRITE, BLOCK, NUGGET }) {
			Box on = Fit.of(b, b, On.WALL, 0).box();
			assertTrue(on.z1() < .5 && on.z1() > .47, "" + on);
			assertEquals(1, on.y0() + on.y1(), 1e-9);
		}
	}

	@Test void underACeilingItHangs() {
		Box on = Fit.of(ROCKET, SPRITE, On.CEILING, 0).box();
		assertTrue(on.y1() < 1 && on.y1() > .97, "" + on);
	}

	@Test void aCarpetAtAWallShowsItsTop() {
		assertTrue(CARPET.lies());
		assertFalse(BLOCK.lies());
		assertFalse(SPRITE.lies());
		Box up = CARPET.stood();
		assertTrue(up.flat() && !up.lies());
		// Its top was at -.22; the front is in the north, so it looks there now.
		assertEquals(.22, up.z0(), 1e-9);
		assertEquals(.25, up.z1(), 1e-9);
		assertEquals(.62, Fit.of(up, up, On.WALL, 0).box().high(), 1e-9);
	}

	@Test void theOutlineTurnsWithItAndCanBeHit() {
		Fit wall = Fit.of(SPRITE, SPRITE, On.WALL, 0);
		Box south = wall.outline(On.WALL, 0), west = wall.outline(On.WALL, 90), north = wall.outline(On.WALL, 180), east = wall.outline(On.WALL, 270);
		assertTrue(south.z1() < .2 && south.z0() < .05, "looks south, so the wall is in the north: " + south);
		assertTrue(west.x0() > .8 && west.x1() > .95, "looks west, the wall is in the east: " + west);
		assertTrue(north.z0() > .8, "" + north);
		assertTrue(east.x1() < .2, "" + east);
		for (Box b : new Box[] { SPRITE, BLOCK, CARPET, NUGGET, ROCKET }) for (On on : On.values()) for (int turn = 0; turn < 16; turn++) {
			if (on == On.WALL && turn % 4 != 0) continue;
			Fit f = Fit.of(b, b.flat() ? SPRITE : b, on, 0);
			Box o = f.outline(on, turn * 22.5f);
			assertTrue(o.wide() > .099 && o.deep() > .099 && o.high() > .199, on + " " + o);
			assertTrue(Math.max(o.wide(), o.deep()) > .239, on + " " + o);
			inside(o);
		}
	}

	@Test void itStandsOnAChestButNotInASlab() {
		assertEquals(.125, Fit.sink(.875), 1e-9);
		assertEquals(.0625, Fit.sink(.9375), 1e-9);
		assertEquals(0, Fit.sink(.5));
		assertEquals(0, Fit.sink(1));
		assertEquals(0, Fit.sink(1.5));
		assertEquals(.002 - .125, Fit.of(SPRITE, SPRITE, On.FLOOR, .125).box().y0(), 1e-9);
	}
}
