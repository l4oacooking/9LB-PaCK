package dev.season.cars;

/** The seven cars. Weight in kg, lengths in metres (one block), power in kW, top speed in metres a second (a game world is small, so lower than the real ones). */
public enum Model {
	SILVERADO("Chevrolet Silverado Trail Boss", 2300, 3.213, 5.36, 2.06, 1.97, 2, 54, .55, 265, 38, Axle.REAR, .92, .92, 0),
	HILUX("Toyota Hilux", 1750, 3.085, 5.12, 1.79, 1.60, 5, 54, .56, 118, 33, Axle.REAR, .88, .90, 5),
	G80("Genesis G80", 1900, 3.01, 4.995, 1.925, 1.465, 5, 27, .52, 223, 44, Axle.REAR, 1.02, .55, 0),
	ACCORD("Honda Accord", 1500, 2.83, 4.90, 1.86, 1.45, 5, 27, .60, 143, 41, Axle.FRONT, .98, .55, 0),
	MOHAVE("Kia Mohave", 2150, 2.895, 4.93, 1.915, 1.81, 7, 27, .54, 190, 38, Axle.REAR, .92, .85, 0),
	ACCENT("Hyundai Accent", 1150, 2.57, 4.37, 1.70, 1.45, 5, 27, .61, 92, 35, Axle.FRONT, .93, .55, 0),
	BLACKWING("Cadillac CT5-V Blackwing", 1870, 2.947, 4.94, 1.88, 1.43, 5, 27, .53, 498, 55, Axle.REAR, 1.10, .45, 0);

	public enum Axle { FRONT, REAR }

	public static final long PRICE = 15_000, TOW = 100;

	/** {@code front}: how much of the weight rests on the front wheels. {@code rough}: how well it does off the road, 1 = as well as on it. */
	public final double mass, wheelbase, length, width, height, front, power, top, grip, rough;
	/** {@code slots}: what fits into the bed or the boot. {@code gears}: 0 = automatic. */
	public final int seats, slots, gears;
	public final Axle driven;
	public final String label;

	Model(String label, double mass, double wheelbase, double length, double width, double height, int seats, int slots, double front, double kilowatts, double top, Axle driven, double grip, double rough, int gears) {
		this.label = label; this.mass = mass; this.wheelbase = wheelbase; this.length = length; this.width = width; this.height = height; this.seats = seats; this.slots = slots;
		this.front = front; this.power = kilowatts * 1000; this.top = top; this.driven = driven; this.grip = grip; this.rough = rough; this.gears = gears;
	}

	public static Model of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
	public static Model of(String name) { for (Model m : values()) if (m.name().equalsIgnoreCase(name)) return m; return ACCENT; }

	/** Where somebody sits: ahead of the middle, to the right of it, above the ground. 0 is the driver, on the left. */
	public double[] seat(int i) {
		double up = height - (this == SILVERADO ? 1.36 : 1.30), out = width * .21;
		if (i < 2) return new double[] { seats <= 3 ? .05 : .18, i == 0 ? -out : out, up };
		if (seats <= 3) return new double[] { .05, 0, up };
		if (i < 5) return new double[] { -.72, i == 2 ? -out : i == 3 ? out : 0, up };
		return new double[] { -1.50, i == 5 ? -out : out, up };
	}
}
