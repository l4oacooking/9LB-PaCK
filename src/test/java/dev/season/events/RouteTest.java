package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RouteTest {
	private static final Route.Spot MIDDLE = new Route.Spot(1000, -500);

	@Test void placesKeepTheirDistance() {
		Random r = new Random(4);
		List<Route.Closed> homes = List.of(new Route.Closed(1400, -500, 200), new Route.Closed(1000, 0, 150));
		for (int i = 0; i < 1000; i++) {
			Route.Spot s = Route.spot(r, MIDDLE, 300, 800, homes);
			double far = s.far(1000, -500);
			assertTrue(far >= 298 && far <= 802, "" + far);
			for (Route.Closed c : homes) assertFalse(c.has(s.x(), s.z()), "at somebody's home");
		}
		assertNull(Route.spot(r, MIDDLE, 300, 800, List.of(new Route.Closed(1000, -500, 900))), "everything is closed");
	}

	@Test void linesAndSquares() {
		Route.Closed c = new Route.Closed(0, 0, 10);
		assertTrue(Route.touches(new Route.Spot(-50, 0), new Route.Spot(50, 0), c), "right through, though both ends are far away");
		assertTrue(Route.touches(new Route.Spot(0, 0), new Route.Spot(2, 2), c), "inside");
		assertTrue(Route.touches(new Route.Spot(-15, 0), new Route.Spot(0, 15), new Route.Closed(0, 0, 8)), "over the corner");
		assertFalse(Route.touches(new Route.Spot(-50, 11), new Route.Spot(50, 11), c));
		assertFalse(Route.touches(new Route.Spot(11, -50), new Route.Spot(11, 50), c));
		assertFalse(Route.touches(new Route.Spot(-50, 0), new Route.Spot(-11, 0), c), "ends before it");
	}

	@Test void roadsPassNoHome() {
		Random r = new Random(5);
		for (int i = 0; i < 200; i++) {
			List<Route.Closed> homes = new ArrayList<>();
			for (int h = 0; h < 6; h++) homes.add(new Route.Closed(1000 + r.nextInt(600) - 300, -500 + r.nextInt(600) - 300, 36));
			List<Route.Spot> road = Route.road(r, MIDDLE, 660, homes, x -> 0);
			if (road == null) continue;
			assertEquals(3, road.size());
			assertEquals(660, Route.length(road), 6);
			for (Route.Spot s : Route.samples(road, 1)) for (Route.Closed c : homes) assertFalse(c.has(s.x(), s.z()));
			assertTrue(Route.samples(road, 5).stream().mapToDouble(s -> s.far(1000, -500)).min().orElseThrow() < 400, "nobody would get there in time");
		}
		assertNotNull(Route.road(r, MIDDLE, 660, List.of(), x -> 0));
		assertNull(Route.road(r, MIDDLE, 660, List.of(new Route.Closed(1000, -500, 2000)), x -> 0));
	}

	@Test void theDriestRoadWins() {
		// Everything in the north is water.
		List<Route.Spot> road = Route.road(new Random(6), new Route.Spot(0, 0), 600, List.of(), r -> Route.samples(r, 20).stream().filter(s -> s.z() < -100).count());
		long wet = Route.samples(road, 20).stream().filter(s -> s.z() < -100).count();
		assertEquals(0, wet);
	}

	@Test void alongAndBack() {
		List<Route.Spot> road = List.of(new Route.Spot(0, 0), new Route.Spot(100, 0), new Route.Spot(100, 50));
		assertEquals(150, Route.length(road));
		assertEquals(new Route.Spot(30, 0), Route.along(road, 30));
		assertEquals(new Route.Spot(100, 20), Route.along(road, 120));
		assertEquals(new Route.Spot(100, 50), Route.along(road, 1000), "stays at the end");
		assertEquals(new Route.Spot(0, 0), Route.along(road, -5));
		for (double d = 0; d <= 150; d += 7) { Route.Spot s = Route.along(road, d); assertEquals(d, Route.done(road, s.x(), s.z()), 1e-6); }
		assertEquals(30, Route.done(road, 30, 9), 1e-6, "beside the road");
	}
}
