package dev.season.cars;

/**
 * How a car moves over flat ground, without anything of Minecraft in it. Two axles, each with tyres that hold up to a limit and slide beyond it:
 * the handbrake (or much power on the rear wheels) takes the hold of the rear, and the car drifts.
 * Keys are all or nothing, so the car helps like a driver would: it steers against the slide and does not let it become a spin.
 */
public final class Drive {
	private static final double G = 9.81, STEP = .005, SLOW = 4, WIDEST = Math.toRadians(48);
	private static final int STEPS = 10;

	public final Model car;
	/** Along the car and to its right in metres a second, turning to the right in radians a second, angle of the front wheels to the right. */
	public double ahead, side, turn, wheels;
	/** Direction like Minecraft's yaw, but in radians; the way since the last tick in metres. */
	public double yaw, dx, dz;
	private double rearSlip;
	/** Only with a manual gearbox: -1 backwards, 0 none, 1 and up. */
	public int gear = 1;

	public Drive(Model car) { this.car = car; }

	/** One tick. {@code gas} -1 (brake, then backwards) to 1, {@code steer} -1 (left) to 1 (right). */
	public void tick(double gas, double steer, boolean handbrake, Ground ground) {
		dx = dz = 0;
		for (int i = 0; i < STEPS; i++) step(Math.clamp(gas, -1, 1), Math.clamp(steer, -1, 1), handbrake, ground);
	}

	public double speed() { return Math.hypot(ahead, side); }

	/** Angle between where the car points and where it goes, to the right positive. 0 when it hardly moves. */
	public double slide() { return speed() < 2 ? 0 : Math.atan2(side, Math.abs(ahead)); }

	/** Rear tyres sliding sideways: smoke, marks and noise. */
	public boolean drifting() { return ahead > SLOW && Math.abs(rearSlip) > .17; }

	private void step(double gas, double steer, boolean handbrake, Ground ground) {
		double m = car.mass, l = car.wheelbase, a = l * (1 - car.front), b = l * car.front, v = Math.abs(ahead), slide = slide();
		double hold = car.grip * (ground == Ground.ROAD || ground == Ground.ICE ? ground.grip : ground.grip + (1 - ground.grip) * .6 * car.rough);
		double nf = m * G * car.front, nr = m * G - nf;

		// Front wheels: less angle the faster it goes, and with the slide, as a driver does who steers against it.
		double most = Math.min(Math.toRadians(36), Math.atan(l * hold * G * .82 / Math.max(1, v * v)) + Math.toRadians(.4));
		double out = ahead > SLOW ? Math.signum(rearSlip) * Math.max(0, Math.abs(rearSlip) - .07) : 0;
		double want = steer * (most * (handbrake ? 1.8 : 1) + Math.min(.30, Math.abs(out) * .5)) + out * .85;
		wheels += Math.clamp(Math.clamp(want, -.66, .66) - wheels, -STEP * 4, STEP * 4);

		// Engine and brakes.
		double push = 0, brakes = 0;
		if (car.gears > 0) { if (gas > 0) push = gas * pull(v) * (gear < 0 ? -1 : 1); else brakes = -gas * m * G; }
		else if (gas > 0 && ahead > -.5) push = v >= car.top ? 0 : gas * Math.min(car.power * .8 / Math.max(v, 3), m * 7.5) * Math.min(1, (car.top - v) / 4);
		else if (gas < 0 && ahead < .5) push = v >= 8 ? 0 : gas * m * 2.5;
		else brakes = Math.abs(gas) * m * G;
		// Turning faster than the gear allows, the engine holds the car back.
		if (car.gears > 0 && gear != 0 && v > reach(gear) + .5) brakes += m * 2.2;
		double way = Math.signum(ahead), limitF = hold * nf, limitR = hold * nr;
		double xf = -way * brakes * .65, xr = -way * brakes * .35;
		if (car.driven == Model.Axle.FRONT) xf += push; else xr += push;
		if (handbrake) xr = -way * limitR * .55;
		xf = Math.clamp(xf, -limitF, limitF); xr = Math.clamp(xr, -limitR, limitR);

		// What the tyres use to push or brake, they cannot use to hold the car sideways.
		double slipF = Math.atan2(side + a * turn, Math.max(v, 1)) - wheels * (ahead < 0 ? -1 : 1);
		rearSlip = Math.atan2(side - b * turn, Math.max(v, 1));
		double yf = -limitF * left(xf / limitF, .45) * tyre(slipF), yr = -limitR * (handbrake ? .32 : left(xr / limitR, .55)) * tyre(rearSlip);

		// Hardly moving, tyres do not slide: the car follows its front wheels instead (below).
		double roll = Math.clamp(1 - (speed() - 1) / (SLOW - 1), 0, 1);
		yf *= 1 - roll; yr *= 1 - roll;
		double drag = way * (m * G * (ground.drag * (1.6 - car.rough)) + .45 * v * v);
		double sin = Math.sin(wheels), cos = Math.cos(wheels), fx = xf * cos - yf * sin + xr - drag, fy = yf * cos + xf * sin + yr;
		double inertia = m * a * b * 1.05, before = ahead;
		ahead += (fx / m + side * turn) * STEP;
		side += (fy / m - before * turn) * STEP;
		turn += (a * (yf * cos + xf * sin) - b * yr) / inertia * STEP;

		// Nobody wants to spin: the wider the slide, the harder it is to make it wider still.
		double over = Math.abs(slide) / WIDEST;
		if (ahead > SLOW && over > .55 && turn * slide < 0) turn -= turn * Math.min(1, (over - .55) * 14 * STEP * 2);

		if (roll > 0) {
			double follow = ahead * Math.tan(wheels) / l, k = Math.min(1, roll * STEP * 40);
			turn += (follow - turn) * k; side += (follow * b - side) * k;
		}
		if (push == 0 && Math.abs(ahead) < .15) { ahead = 0; side *= .8; turn *= .8; }

		yaw += turn * STEP;
		double s = Math.sin(yaw), c = Math.cos(yaw);
		dx += (-s * ahead - c * side) * STEP;
		dz += (c * ahead - s * side) * STEP;
	}

	/** How fast a gear of the manual box goes, in metres a second. */
	public double reach(int gear) { return gear < 0 ? 7 : gear == 0 ? 0 : car.top * (.24 + .76 * (gear - 1) / (car.gears - 1)); }

	/** 0 to 1 and a little more: how fast the engine turns, for the needle and the sound. */
	public double revs() {
		double v = Math.abs(ahead);
		if (car.gears > 0) return gear == 0 ? .15 : Math.clamp(.15 + .85 * v / reach(gear), .15, 1.1);
		double part = v / car.top * 6, in = part - Math.floor(part);
		return v < .5 ? .15 : Math.clamp(part < 1 ? .2 + .7 * in : .5 + .4 * in, .15, 1);
	}

	/** What the engine gives in this gear: little when it turns too slowly, nothing beyond the end of the gear. */
	private double pull(double v) {
		if (gear == 0) return 0;
		double end = reach(gear), part = v / end;
		if (part >= 1) return 0;
		double turns = gear == 1 || gear < 0 ? 1 : Math.clamp(part / .45, .12, 1);
		return Math.min(car.power * .8 / Math.max(v, 3), car.mass * 7.5 / Math.pow(Math.max(1, gear), .6)) * turns * Math.min(1, (1 - part) * 8);
	}

	private static double left(double used, double least) { return Math.max(least, Math.sqrt(Math.max(0, 1 - used * used))); }

	/** Hold of a tyre at this angle: full at about 8 degrees, a little less when it slides. */
	private static double tyre(double slip) { return Math.sin(1.45 * Math.atan(11 * slip)); }
}
