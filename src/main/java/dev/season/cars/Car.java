package dev.season.cars;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A car in the world. It is never saved with it: whose it is, where it stands and what lies in it is in {@link Garage}, which makes this body where the world is running.
 * While somebody drives, their own game moves it, so steering feels direct however far the server is; the server checks every step ({@link CarsNet}).
 */
public final class Car extends Entity {
	/** What the others see and hear. */
	public static final int LIGHTS = 1, HORN = 2, BRAKE = 4, GAS = 8, HAND = 16, DRIFT = 32, BACK = 64;

	private static final EntityDataAccessor<Integer> MODEL = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT), SHOWS = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> WHEELS = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT), SPEED = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT), REVS = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);

	/** Who it is in the garage; null for one that was summoned by hand, and those go away. */
	UUID owned;
	private final InterpolationHandler glide = new InterpolationHandler(this, 3);
	/** Only in the game of whoever drives (and in tests). */
	private Drive drive;
	private double front, rear, falling;
	private boolean settled;
	/** For the picture: how far the wheels have turned, and how the body leans. */
	public float rolled, rolledO, lean, leanO, steer, steerO;
	/** Set by the players' side: one tick of driving, called at the right moment of this car's own tick. */
	public static java.util.function.Consumer<Car> driver = c -> {};
	/** In the driver's own game, what they do right now. */
	public int doing;

	public Car(EntityType<? extends Car> type, Level level) { super(type, level); noPhysics = true; }

	@Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(MODEL, 0).define(SHOWS, 0).define(WHEELS, 0f).define(SPEED, 0f).define(REVS, .15f); }
	@Override protected void readAdditionalSaveData(ValueInput in) {}
	@Override protected void addAdditionalSaveData(ValueOutput out) {}

	public Model model() { return Model.of(entityData.get(MODEL)); }
	void model(Model m) { paint(m); }
	/** Public for tests. */
	public void paint(Model m) { entityData.set(MODEL, m.ordinal()); drive = null; refreshDimensions(); }
	public boolean shows(int what) { return (entityData.get(SHOWS) & what) != 0; }
	public int shows() { return entityData.get(SHOWS); }
	/** Along the car, in metres a second. */
	public float speed() { return entityData.get(SPEED); }
	public float revs() { return entityData.get(REVS); }
	public float wheels() { return entityData.get(WHEELS); }
	void look(float wheels, float speed, float revs, int shows) { entityData.set(WHEELS, wheels); entityData.set(SPEED, speed); entityData.set(REVS, revs); entityData.set(SHOWS, shows); }

	@Override public EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) { Model m = model(); return EntityDimensions.fixed((float) m.width, (float) m.height); }
	@Override public void onSyncedDataUpdated(EntityDataAccessor<?> what) { super.onSyncedDataUpdated(what); if (MODEL.equals(what)) { drive = null; refreshDimensions(); } }

	// ---- driving ----

	public Drive drive() { if (drive == null || drive.car != model()) drive = new Drive(model()); return drive; }

	/** One tick of driving with these keys. Returns whether it hit something. */
	public boolean roll(double gas, double steering, boolean hand) {
		Drive d = drive();
		Model m = d.car;
		if (!settled) { front = rear = getY(); falling = 0; settled = true; }
		double yaw = Math.toRadians(getYRot());
		boolean flying = Math.min(front, rear) > Footing.ground(level(), getX(), getZ(), Math.max(front, rear) + .2) + .6;
		if (Footing.deepWater(level(), getX(), getY(), getZ())) { d.ahead *= .82; d.side *= .82; gas = Math.clamp(gas, -.15, .15); }
		d.yaw = yaw;
		d.tick(flying ? 0 : gas, flying ? 0 : steering, hand && !flying, flying ? Ground.ICE : Footing.kind(level(), getX(), Math.min(front, rear), getZ()));
		double x = getX() + d.dx, z = getZ() + d.dz;
		// Where nothing is loaded yet, the car waits.
		if (!level().hasChunk(Mth.floor(x + Math.signum(d.dx) * 4) >> 4, Mth.floor(z + Math.signum(d.dz) * 4) >> 4)) { d.ahead = d.side = d.turn = 0; return false; }
		double f = axle(x, z, d.yaw, 1, front), r = axle(x, z, d.yaw, -1, rear);
		boolean hit = false;
		// A body that is inside something already (a wall was built around it) may still get out.
		if ((f > front + Footing.CLIMB || r > rear + Footing.CLIMB || Footing.blocked(level(), m, x, z, d.yaw, Math.max(f, front - .5), Math.max(r, rear - .5)) || other(x, z, d.yaw))
			&& !(Footing.blocked(level(), m, getX(), getZ(), yaw, front, rear) && d.speed() < 4)) {
			hit = true;
			d.ahead *= -.22; d.side *= -.22; d.turn = 0; d.yaw = yaw;
			x = getX(); z = getZ();
			f = axle(x, z, yaw, 1, front); r = axle(x, z, yaw, -1, rear);
		}
		falling = Math.min(falling + .06, 1.6);
		double up = Math.max(.16, Math.min(.45, d.speed() * .05));
		double nf = f > front ? Math.min(f, front + up) : Math.max(f, front - falling), nr = r > rear ? Math.min(r, rear + up) : Math.max(r, rear - falling);
		// A step costs speed, so a mountain is no motorway.
		if (nf > front + .05) d.ahead *= .955;
		if (nf <= f + 1e-6 || nr <= r + 1e-6) falling = .1;
		front = nf; rear = nr;
		float turned = (float) Math.toDegrees(d.yaw);
		setPos(x, (front + rear) / 2, z);
		setYRot(turned);
		setXRot((float) Math.toDegrees(-Math.atan2(front - rear, m.wheelbase)));
		return hit;
	}

	private int still;
	/** Nobody drives: it stays where it is, and only looks now and then whether the ground is still there. */
	void rest() {
		if (still > 10 && tickCount % 10 != 0) return;
		Vec3 was = position();
		float leant = getXRot();
		roll(0, 0, true);
		still = was.distanceToSqr(position()) < 1e-6 && Math.abs(leant - getXRot()) < .01 ? still + 1 : 0;
	}

	/** Forget what the car was doing: somebody else moved it. */
	public void settle() { settled = false; drive = null; }

	/** Ground under an axle: the higher of its two wheels. */
	private double axle(double x, double z, double yaw, int which, double now) {
		Model m = model();
		double a = m.wheelbase / 2 * which, fx = -Math.sin(yaw), fz = Math.cos(yaw), s = m.width / 2 - .15, top = now + Footing.CLIMB;
		return Math.max(Footing.ground(level(), x + fx * a + fz * s, z + fz * a - fx * s, top), Footing.ground(level(), x + fx * a - fz * s, z + fz * a + fx * s, top));
	}

	/** Another car in the way. */
	private boolean other(double x, double z, double yaw) {
		for (Car c : level().getEntitiesOfClass(Car.class, getBoundingBox().inflate(6), c -> c != this && Math.abs(c.getY() - getY()) < 1.6)) {
			double now = gap(getX(), getZ(), Math.toRadians(getYRot()), c), then = gap(x, z, yaw, c);
			if (then < 0 && then < now) return true;
		}
		return false;
	}

	/** Room between two cars, each taken as four circles in a row. Below 0 they touch. */
	private double gap(double x, double z, double yaw, Car c) {
		double best = 99, cy = Math.toRadians(c.getYRot()), a = model().length / 2 - model().width / 2, b = c.model().length / 2 - c.model().width / 2;
		for (int i = -3; i <= 3; i += 2) for (int k = -3; k <= 3; k += 2)
			best = Math.min(best, Math.hypot(x - Math.sin(yaw) * a * i / 3 - c.getX() + Math.sin(cy) * b * k / 3, z + Math.cos(yaw) * a * i / 3 - c.getZ() - Math.cos(cy) * b * k / 3) - (model().width + c.model().width) / 2);
		return best;
	}

	// ---- every tick ----

	/** In this game, somebody at this very keyboard drives it. */
	public boolean mine() { return level().isClientSide() && getFirstPassenger() instanceof Player p && p.isLocalPlayer(); }

	@Override public InterpolationHandler getInterpolation() { return glide; }

	@Override public void tick() {
		super.tick();
		if (level() instanceof ServerLevel s) { Garage.tick(s, this); return; }
		rolledO = rolled; leanO = lean; steerO = steer;
		if (mine()) { glide.cancel(); driver.accept(this); } else { glide.interpolate(); settled = false; }
		float v = mine() ? (float) drive().ahead : speed();
		rolled += v * .05f;
		steer = mine() ? (float) drive().wheels : Mth.lerp(.4f, steer, wheels());
		// Leaning to the side: from the ground under the left and right wheels, and a little from the bend.
		double yaw = Math.toRadians(getYRot()), side = model().width / 2 - .15, top = getY() + .8;
		double right = Footing.ground(level(), getX() - Math.cos(yaw) * side, getZ() - Math.sin(yaw) * side, top), left = Footing.ground(level(), getX() + Math.cos(yaw) * side, getZ() + Math.sin(yaw) * side, top);
		float want = (float) Math.toDegrees(Math.atan2(Mth.clamp(left - right, -.5, .5), side * 2));
		lean = Mth.lerp(.25f, lean, want - (float) Mth.clamp(v * v * Math.tan(steer) / model().wheelbase * .28, -3.5, 3.5));
	}

	// ---- getting in and out ----

	@Override public InteractionResult interact(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		Garage.use(this, p);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override protected boolean canAddPassenger(Entity e) { return e instanceof Player && getPassengers().size() < model().seats; }

	@Override protected Vec3 getPassengerAttachmentPoint(Entity e, EntityDimensions d, float scale) {
		double[] s = model().seat(Math.max(0, getPassengers().indexOf(e)));
		double yaw = Math.toRadians(getYRot()), pitch = Math.toRadians(-getXRot()), ahead = s[0] * Math.cos(pitch) - s[2] * Math.sin(pitch), up = s[2] * Math.cos(pitch) + s[0] * Math.sin(pitch);
		return new Vec3(-Math.sin(yaw) * ahead - Math.cos(yaw) * s[1], up, Math.cos(yaw) * ahead - Math.sin(yaw) * s[1]);
	}

	/** Passengers turn with the car. */
	@Override protected void positionRider(Entity e, MoveFunction move) {
		super.positionRider(e, move);
		float by = Mth.wrapDegrees(getYRot() - yRotO);
		if (level().isClientSide() && by != 0 && Math.abs(by) < 40) { e.setYRot(e.getYRot() + by); e.setYHeadRot(e.getYHeadRot() + by); }
		e.setYBodyRot(getYRot());
	}

	@Override public Vec3 getDismountLocationForPassenger(LivingEntity e) {
		double yaw = Math.toRadians(getYRot()), side = model().width / 2 + .5;
		for (double[] way : List.of(new double[] { 0, -side }, new double[] { 0, side }, new double[] { -model().length / 2 - .5, 0 }, new double[] { model().length / 2 + .5, 0 })) {
			double x = getX() - Math.sin(yaw) * way[0] - Math.cos(yaw) * way[1], z = getZ() + Math.cos(yaw) * way[0] - Math.sin(yaw) * way[1], y = Footing.ground(level(), x, z, getY() + 1.1);
			if (y > getY() - 3 && level().noCollision(e, e.getLocalBoundsForPose(net.minecraft.world.entity.Pose.STANDING).move(x, y, z))) return new Vec3(x, y, z);
		}
		return new Vec3(getX(), getY() + model().height, getZ());
	}

	@Override public boolean isPickable() { return true; }
	@Override public boolean canBeCollidedWith(Entity by) { return by == null || !hasPassenger(by); }
	@Override public boolean hurtServer(ServerLevel level, DamageSource by, float amount) { return false; }
	@Override public boolean ignoreExplosion(Explosion e) { return true; }
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean saveAsPassenger(ValueOutput out) { return false; }
	/** Minecraft would save a vehicle together with the player who leaves in it, and take it out of the world. */
	@Override public boolean hasExactlyOnePlayerPassenger() { return false; }
	@Override public boolean canUsePortal(boolean passengers) { return false; }
	@Override public boolean fireImmune() { return true; }
}
