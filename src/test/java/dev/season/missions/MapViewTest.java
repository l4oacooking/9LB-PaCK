package dev.season.missions;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MapViewTest {
	private static MapView view(double... at) {
		MapView v = new MapView();
		v.size(120, 100);
		v.fit(at, 14);
		return v;
	}

	@Test void everythingFitsOnTheMap() {
		double[] at = { -900, 40, 2300, -700, 10, 10, 500, 1200 };
		MapView v = view(at);
		for (int i = 0; i < at.length; i += 2) {
			assertTrue(v.px(at[i]) >= 13.9 && v.px(at[i]) <= 106.1, "x of place " + i);
			assertTrue(v.py(at[i + 1]) >= 13.9 && v.py(at[i + 1]) <= 86.1, "y of place " + i);
		}
	}

	@Test void onePlaceAloneIsInTheMiddle() {
		MapView v = view(1234, -77);
		assertEquals(60, v.px(1234), 1e-9);
		assertEquals(50, v.py(-77), 1e-9);
		assertEquals(.5, v.scale, 1e-9, "not closer than half a pixel per block");
	}

	@Test void northIsUp() { MapView v = view(0, 0); assertTrue(v.py(-50) < v.py(50)); assertTrue(v.px(-50) < v.px(50)); }

	@Test void zoomKeepsThePlaceUnderTheMouse() {
		MapView v = view(0, 0, 1000, 1000);
		double bx = v.x + (30 - 60) / v.scale;
		v.zoom(3, 30, 80);
		assertEquals(30, v.px(bx), 1e-6);
		for (int i = 0; i < 100; i++) v.zoom(2, 0, 0);
		assertEquals(2, v.scale, 1e-9);
		for (int i = 0; i < 100; i++) v.zoom(.5, 0, 0);
		assertTrue(v.scale > 0 && Double.isFinite(v.x));
	}

	@Test void dragMovesTheLand() { MapView v = view(0, 0); double before = v.px(10); v.drag(7, 0); assertEquals(before + 7, v.px(10), 1e-9); }

	@Test void gridIsRoundAndNotTooNarrow() {
		MapView v = view(0, 0);
		v.scale = .1;
		assertEquals(200, v.grid(20));
		v.scale = 2;
		assertEquals(10, v.grid(20));
		v.scale = 1e-9;
		assertEquals(1_000_000, v.grid(20), "it ends some time");
	}

	@Test void waysHaveTheRightNames() {
		assertEquals("north", MapView.way(0, -10));
		assertEquals("east", MapView.way(10, 0));
		assertEquals("south-west", MapView.way(-10, 10));
		assertEquals("north-west", MapView.way(-10, -10));
		assertEquals("", MapView.way(0, 0));
		assertEquals("SW", MapView.shortWay(-10, 10));
		assertEquals("N", MapView.shortWay(0, -10));
		assertEquals("", MapView.shortWay(0, 0));
		assertEquals("1 block", MapView.far(1.2));
		assertEquals("3,400 blocks", MapView.far(3400));
	}
}
