package dev.season.cars;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DriveTest {
	private static Drive at(Model car, double speed) { Drive d = new Drive(car); d.ahead = speed; return d; }
	private static double degrees(Drive d) { return Math.toDegrees(Math.abs(d.slide())); }
	private static void run(Drive d, int ticks, double gas, double steer, boolean hand, Ground g) { for (int i = 0; i < ticks; i++) tick(d, gas, steer, hand, g); }
	private static void tick(Drive d, double gas, double steer, boolean hand, Ground g) {
		if (d.car.gears > 0) { if (gas < 0 && d.ahead < .5) { d.gear = -1; gas = -gas; } else { d.gear = Math.max(1, d.gear); while (d.gear < d.car.gears && d.ahead > d.reach(d.gear) * .93) d.gear++; while (d.gear > 1 && d.ahead < d.reach(d.gear - 1) * .8) d.gear--; } }
		d.tick(gas, steer, hand, g);
	}

	@Test void everyCarGetsGoingStraightAndKeepsToItsTopSpeed() {
		for (Model m : Model.values()) {
			Drive d = new Drive(m);
			run(d, 20 * 90, 1, 0, false, Ground.ROAD);
			assertTrue(d.ahead > m.top * .85 && d.ahead <= m.top + .1, m + " " + d.ahead);
			assertEquals(0, d.yaw, 1e-6);
		}
	}

	@Test void aNormalBendIsNoDrift() {
		for (Model m : Model.values()) for (int side : new int[] {-1, 1}) {
			Drive d = at(m, 14);
			double worst = 0;
			for (int i = 0; i < 60; i++) { tick(d, .2, side, false, Ground.ROAD); worst = Math.max(worst, degrees(d)); }
			System.out.printf("%s: widest angle in a bend %.1f, turned %.0f degrees%n", m, worst, Math.toDegrees(d.yaw));
			assertTrue(worst < 12, m + " slides " + worst);
			assertFalse(d.drifting(), m + " drifts by itself");
			assertTrue(d.yaw * side > .6, m + " turns " + d.yaw);
		}
	}

	@Test void theHandbrakeMakesEveryCarDrift() {
		for (Model m : Model.values()) for (int side : new int[] {-1, 1}) {
			Drive d = at(m, 18);
			run(d, 16, 0, side, true, Ground.ROAD);
			assertTrue(d.drifting() && degrees(d) > 15, m + " " + degrees(d));
			assertTrue(d.slide() * side < 0, m + " the tail goes to the outside");
		}
	}

	@Test void gasAndSteeringKeepTheDriftOfRearWheelCars() {
		for (Model m : Model.values()) if (m.driven == Model.Axle.REAR) {
			Drive d = at(m, 18);
			run(d, 14, 0, 1, true, Ground.ROAD);
			int sliding = 0;
			for (int i = 0; i < 60; i++) { tick(d, 1, 1, false, Ground.ROAD); if (d.drifting()) sliding++; }
			System.out.printf("%s: drifts %d of 60 ticks, %.0f degrees, %.0f km/h%n", m, sliding, degrees(d), d.speed() * 3.6);
			assertTrue(sliding > 35, m + " only " + sliding);
		}
	}

	@Test void aDriftNeverBecomesASpin() {
		for (Model m : Model.values()) for (double speed : new double[] {10, 18, 28}) for (Ground g : new Ground[] {Ground.ROAD, Ground.GRASS, Ground.LOOSE}) {
			Drive d = at(m, Math.min(speed, m.top));
			double worst = 0;
			for (int i = 0; i < 100; i++) { tick(d, i < 20 ? 0 : 1, 1, i < 20, g); if (d.ahead > 4 || d.ahead < 0 && d.speed() > 4) worst = Math.max(worst, d.ahead < 0 ? 180 : degrees(d)); }
			assertTrue(worst < 65, m + " at " + speed + " on " + g + ": " + worst);
		}
	}

	@Test void lettingGoEndsTheDrift() {
		for (Model m : Model.values()) {
			Drive d = at(m, 20);
			run(d, 16, 0, 1, true, Ground.ROAD);
			run(d, 40, .2, 0, false, Ground.ROAD);
			assertTrue(degrees(d) < 5 && Math.abs(d.turn) < .15, m + " " + degrees(d) + " turning " + d.turn);
		}
	}

	@Test void brakesStopItAndThenItGoesBackwards() {
		for (Model m : Model.values()) {
			Drive d = at(m, 15);
			int ticks = 0;
			while (d.ahead > .5 && ticks < 200) { tick(d, -1, 0, false, Ground.ROAD); ticks++; }
			assertTrue(ticks < 60, m + " " + ticks);
			run(d, 40, -1, 0, false, Ground.ROAD);
			assertTrue(d.ahead < -2 && d.ahead > -8.5, m + " " + d.ahead);
		}
	}

	@Test void standingStillItStays() {
		Drive d = new Drive(Model.ACCENT);
		run(d, 100, 0, 1, false, Ground.ROAD);
		assertEquals(0, d.speed(), 1e-9);
		assertEquals(0, d.yaw, 1e-9);
	}

	@Test void pickupsAreBetterOffTheRoadAndSlowerOnIt() {
		Drive hilux = new Drive(Model.HILUX), g80 = new Drive(Model.G80);
		run(hilux, 400, 1, 0, false, Ground.ROAD); run(g80, 400, 1, 0, false, Ground.ROAD);
		assertTrue(g80.ahead > hilux.ahead);
		Drive road = new Drive(Model.G80), sand = new Drive(Model.G80);
		run(road, 1200, 1, 0, false, Ground.ROAD); run(sand, 1200, 1, 0, false, Ground.LOOSE);
		assertTrue(sand.ahead < road.ahead);
	}

	@Test void steeringRightTurnsRightAsMinecraftCountsIt() {
		Drive d = at(Model.ACCORD, 8);
		double x = 0;
		for (int i = 0; i < 20; i++) { tick(d, .2, 1, false, Ground.ROAD); x += d.dx; }
		assertTrue(d.yaw > 0 && x < 0, "looking south, right is west");
	}

	@Test void theManualGearboxNeedsTheRightGear() {
		Drive low = new Drive(Model.HILUX), high = new Drive(Model.HILUX), none = new Drive(Model.HILUX);
		high.gear = 5; none.gear = 0;
		for (int i = 0; i < 60; i++) { low.tick(1, 0, false, Ground.ROAD); high.tick(1, 0, false, Ground.ROAD); none.tick(1, 0, false, Ground.ROAD); }
		assertEquals(0, none.ahead, 1e-9);
		assertTrue(low.ahead > high.ahead * 2 && low.ahead <= low.reach(1) + .2, low.ahead + " " + high.ahead);
		low.gear = -1;
		for (int i = 0; i < 200; i++) low.tick(low.ahead > .2 ? -1 : 1, 0, false, Ground.ROAD);
		assertTrue(low.ahead < -3, "backwards " + low.ahead);
	}
}
