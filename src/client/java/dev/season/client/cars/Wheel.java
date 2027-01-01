package dev.season.client.cars;

import dev.season.cars.Car;
import dev.season.cars.CarsNet;
import dev.season.cars.Drive;
import dev.season.client.ClientNet;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Driving with the keys one walks with: gas, brake, left, right; jumping is the handbrake. No keys of its own, so nothing clashes:
 * the key that swaps hands turns the lights on, the mouse blows the horn, and in a car with a gearbox its two buttons change gear.
 */
final class Wheel {
	/** What is on the keys, shown to the driver for a while. */
	static long since;
	private static boolean lights, sees;
	private static int gone = -1;
	private static double distance;

	private Wheel() {}

	static Car car() { LocalPlayer p = Minecraft.getInstance().player; return p != null && p.getVehicle() instanceof Car c ? c : null; }
	static Car driven() { Car c = car(); return c != null && c.mine() ? c : null; }

	private static boolean taken(KeyMapping key) { boolean any = false; while (key.consumeClick()) any = true; return any; }

	/** Before Minecraft looks at the keys itself. */
	static void before(Minecraft mc) {
		Car c = car();
		camera(mc, c);
		if (mc.player == null || mc.level == null) { gone = -1; return; }
		if (c == null) { gone = -1; if (mc.screen == null) reach(mc); return; }
		if (c.getId() != gone) { gone = c.getId(); since = Util.getMillis(); lights = c.shows(Car.LIGHTS); c.settle(); }
		if (!c.mine() || mc.screen != null) return;
		Options o = mc.options;
		boolean left = taken(o.keyAttack), right = taken(o.keyUse), middle = taken(o.keyPickItem);
		if (taken(o.keySwapOffhand)) lights = !lights;
		if (c.model().gears > 0) {
			Drive d = c.drive();
			int was = d.gear;
			if (right) d.gear = Math.min(c.model().gears, d.gear + 1);
			if (left && (d.gear > 0 || Math.abs(d.ahead) < 3)) d.gear = Math.max(-1, d.gear - 1);
			if (was != d.gear) Sounds.click(c);
		}
		horn = o.keyPickItem.isDown() || c.model().gears == 0 && o.keyAttack.isDown() || middle;
		// Nobody hits or places blocks while driving.
		if (c.model().gears > 0) o.keyAttack.setDown(false);
		o.keyUse.setDown(false);
	}

	private static boolean horn;

	/** One tick of the car, called by itself between "where it was" and "where it is". */
	static void tick(Car c) {
		Minecraft mc = Minecraft.getInstance();
		Options o = mc.options;
		boolean free = mc.screen == null && mc.isWindowActive();
		double gas = !free ? 0 : (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0), steer = !free ? 0 : (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0);
		boolean hand = free && o.keyJump.isDown();
		Drive d = c.drive();
		double speed = d.speed();
		boolean hit = c.roll(gas, steer, hand);
		if (hit && speed > 2.5) Sounds.bump(c, speed);
		int shows = (lights ? Car.LIGHTS : 0) | (free && horn ? Car.HORN : 0) | (gas < 0 && d.ahead > .5 ? Car.BRAKE : 0) | (gas > 0 || gas < 0 && d.ahead < .5 ? Car.GAS : 0) | (hand ? Car.HAND : 0) | (d.drifting() ? Car.DRIFT : 0) | (d.ahead < -.3 ? Car.BACK : 0);
		c.doing = shows;
		ClientNet.send(new CarsNet.Step(c.getId(), c.getX(), c.getY(), c.getZ(), c.getYRot(), c.getXRot(), (float) d.wheels, (float) d.ahead, (float) d.revs(), shows));
	}

	/** The server put the car back. */
	static void back(CarsNet.Back m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(m.car()) instanceof Car c) || !c.mine()) return;
		c.setPos(m.x(), m.y(), m.z());
		c.setYRot(m.yaw());
		c.settle();
	}

	// ---- getting in ----

	/** The box of an entity is square, a car is long: whoever clicks the bonnet or the boot means the car, too. */
	private static void reach(Minecraft mc) {
		if (mc.player.isSpectator() || !mc.options.keyUse.isDown()) { clicked = false; return; }
		if (clicked) return;
		clicked = true;
		Vec3 eye = mc.player.getEyePosition(), way = mc.player.getViewVector(1);
		HitResult before = mc.hitResult;
		double most = before == null || before.getType() == HitResult.Type.MISS ? 4.5 : Math.min(4.5, before.getLocation().distanceTo(eye));
		if (before instanceof net.minecraft.world.phys.EntityHitResult) return;
		Car best = null;
		for (Car c : mc.level.getEntitiesOfClass(Car.class, mc.player.getBoundingBox().inflate(7))) {
			double yaw = Math.toRadians(c.getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw), x = eye.x - c.getX(), z = eye.z - c.getZ();
			Vec3 from = new Vec3(x * cos + z * sin, eye.y - c.getY(), -x * sin + z * cos), to = new Vec3(way.x * cos + way.z * sin, way.y, -way.x * sin + way.z * cos);
			double w = c.model().width / 2, l = c.model().length / 2;
			var hit = new net.minecraft.world.phys.AABB(-w, 0, -l, w, c.model().height, l).clip(from, from.add(to.scale(most)));
			if (hit.isPresent()) { best = c; most = hit.get().distanceTo(from); }
		}
		if (best == null) return;
		taken(mc.options.keyUse);
		mc.gameMode.interact(mc.player, best, InteractionHand.MAIN_HAND);
	}
	private static boolean clicked;

	/** From outside, a car needs more room in the picture than a player. */
	private static void camera(Minecraft mc, Car c) {
		if (mc.player == null) { sees = false; return; }
		if (sees == (c != null)) return;
		AttributeInstance far = mc.player.getAttribute(Attributes.CAMERA_DISTANCE);
		if (far == null) return;
		if (c != null) { distance = far.getBaseValue(); far.setBaseValue(Math.max(distance, c.model().length * 1.35)); } else far.setBaseValue(distance);
		sees = c != null;
	}
	/** A new player after dying or changing worlds has the usual distance. */
	static void forget() { sees = false; lights = false; horn = false; gone = -1; }

	// ---- smoke, dust and marks, for every car one can see ----

	static void trail(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		List<Car> cars = mc.level.getEntitiesOfClass(Car.class, mc.player.getBoundingBox().inflate(80));
		for (Car c : cars) {
			int shows = c.mine() ? c.doing : c.shows();
			Shape s = Shape.of(c.model());
			if (s == null) continue;
			boolean slides = (shows & Car.DRIFT) != 0 || (shows & Car.HAND) != 0 && Math.abs(c.mine() ? c.drive().ahead : c.speed()) > 3;
			double v = Math.abs(c.mine() ? c.drive().ahead : c.speed()), yaw = Math.toRadians(c.getYRot()), fx = -Math.sin(yaw), fz = Math.cos(yaw);
			for (int i = 2; i < 4; i++) {
				double x = c.getX() + fx * s.wheels[i][2] + fz * s.wheels[i][0], z = c.getZ() + fz * s.wheels[i][2] - fx * s.wheels[i][0], y = c.getY() + Math.sin(Math.toRadians(-c.getXRot())) * s.wheels[i][2];
				BlockPos under = BlockPos.containing(x, y - .1, z);
				BlockState ground = mc.level.getBlockState(under);
				boolean there = !ground.isAir() && ground.getRenderShape() != RenderShape.INVISIBLE, soft = ground.is(net.minecraft.tags.BlockTags.DIRT) || ground.is(net.minecraft.tags.BlockTags.SAND) || ground.is(net.minecraft.tags.BlockTags.SNOW);
				if (there && slides && v > 2 && !soft) for (int k = 0; k < 2; k++) mc.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x + (mc.level.random.nextDouble() - .5) * .3, y + .1, z + (mc.level.random.nextDouble() - .5) * .3, fx * -.01, .012, fz * -.01);
				if (there && soft && (v > 7 || slides && v > 2) && mc.level.random.nextInt(slides ? 1 : 3) == 0) for (int k = 0; k < (slides ? 4 : 1); k++) mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + .1, z, -fx * v * .1, .6, -fz * v * .1);
				Marks.at(c, i - 2, slides && v > 2 && there ? new Vec3(x, y, z) : null, yaw);
			}
		}
	}
}
