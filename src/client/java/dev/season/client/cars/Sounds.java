package dev.season.client.cars;

import dev.season.cars.Car;
import dev.season.cars.Cars;
import dev.season.cars.Model;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** Engine, horn and tyres of every car near by. */
final class Sounds {
	private enum What { ENGINE, HORN, TYRES }

	/** One that goes on for as long as there is a reason, and comes and goes softly. */
	private static final class Loop extends AbstractTickableSoundInstance {
		private final Car car;
		private final What what;

		Loop(Car car, What what, SoundEvent sound) {
			super(sound, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.car = car; this.what = what;
			looping = true; delay = 0; volume = .01f;
			tick();
		}

		@Override public boolean canStartSilent() { return true; }

		@Override public void tick() {
			if (car.isRemoved()) { stop(); return; }
			x = car.getX(); y = car.getY() + .6; z = car.getZ();
			boolean mine = car.mine();
			int shows = mine ? car.doing : car.shows();
			float want, to = 1;
			switch (what) {
				case ENGINE -> {
					float revs = mine ? (float) car.drive().revs() : car.revs();
					want = !running(car) ? 0 : (.34f + .46f * revs) * ((shows & Car.GAS) != 0 ? 1 : .6f);
					to = .52f + 1.25f * revs;
				}
				case HORN -> want = (shows & Car.HORN) != 0 ? 1 : 0;
				default -> {
					float v = Math.abs(mine ? (float) car.drive().ahead : car.speed());
					want = (shows & Car.DRIFT) != 0 || (shows & Car.HAND) != 0 && v > 3 ? Math.min(.9f, .25f + v * .04f) : 0;
					to = .85f + Math.min(.35f, v * .012f);
				}
			}
			volume = Mth.lerp(what == What.HORN ? .7f : .3f, volume, want);
			pitch = what == What.ENGINE ? Mth.lerp(.35f, pitch, to) : to;
			if (volume < .01f && want == 0) stop();
		}
	}

	private static final Map<Integer, Loop> PLAYING = new HashMap<>();

	private Sounds() {}

	static void forget() { PLAYING.clear(); }

	private static boolean running(Car c) { return c.getFirstPassenger() instanceof Player; }

	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		PLAYING.values().removeIf(l -> l.isStopped() || !mc.getSoundManager().isActive(l) && l.car.tickCount % 20 == 0);
		for (Car c : mc.level.getEntitiesOfClass(Car.class, mc.player.getBoundingBox().inflate(64))) {
			int shows = c.mine() ? c.doing : c.shows();
			Model m = c.model();
			if (running(c)) play(mc, c, What.ENGINE, m == Model.SILVERADO || m == Model.BLACKWING || m == Model.MOHAVE ? Cars.DEEP : Cars.ENGINE);
			if ((shows & Car.HORN) != 0) play(mc, c, What.HORN, Cars.HORN);
			if ((shows & Car.DRIFT) != 0 || (shows & Car.HAND) != 0 && Math.abs(c.speed()) > 3) play(mc, c, What.TYRES, Cars.TYRES);
		}
	}

	private static void play(Minecraft mc, Car c, What what, SoundEvent sound) {
		int key = c.getId() * 3 + what.ordinal();
		if (PLAYING.containsKey(key)) return;
		Loop l = new Loop(c, what, sound);
		PLAYING.put(key, l);
		mc.getSoundManager().play(l);
	}

	static void bump(Car c, double speed) { c.level().playLocalSound(c.getX(), c.getY() + .6, c.getZ(), Cars.BUMP, SoundSource.NEUTRAL, (float) Math.min(1, .2 + speed * .05), .9f + c.level().random.nextFloat() * .2f, false); }
	static void click(Car c) { c.level().playLocalSound(c.getX(), c.getY() + .6, c.getZ(), Cars.DOOR, SoundSource.NEUTRAL, .25f, 1.7f, false); }
	static void door(Car c) { c.level().playLocalSound(c.getX(), c.getY() + .8, c.getZ(), Cars.DOOR, SoundSource.NEUTRAL, .8f, 1, false); }
}
