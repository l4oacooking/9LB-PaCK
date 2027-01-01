package dev.season.test.cars;

import dev.season.cars.Car;
import dev.season.cars.Model;

/** For a car without an owner, which a player never sees. */
final class Peek {
	private Peek() {}
	static void model(Car c, Model m) { c.paint(m); }
}
