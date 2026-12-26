package dev.season.events;

import dev.season.api.Homes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The money cart with its driver and two llamas in front, all one entity. Not saved: {@link Cart} knows where it is and makes a new one. */
public final class CartEntity extends Entity {
	/** Blocks from the middle of the cart to the noses of the llamas. */
	private static final double FRONT = 5;
	private static final int REACH = 34;
	/** So long it waits behind something on the road before it looks for a way around. */
	private static final int PATIENCE = 220;
	private static final String[] ANGRY = {"Hey! Out of the way!", "This is a road!", "I have a timetable!", "Move, please. The llamas spit."};

	private static final EntityDataAccessor<Boolean> STOPPED = SynchedEntityData.defineId(CartEntity.class, EntityDataSerializers.BOOLEAN), OPEN = SynchedEntityData.defineId(CartEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> KNOCKS = SynchedEntityData.defineId(CartEntity.class, EntityDataSerializers.INT);
	private final InterpolationHandler glide = new InterpolationHandler(this, 4);

	private List<CartPath.Step> path = List.of();
	private int step, waits, scared, quiet, talks, alone, sinceKnock = 100, still;
	private double speed;
	private Vec3 lastSeen = Vec3.ZERO;
	/** On the client: how far the wheels have rolled, in blocks, and how fast it goes; the values of the last tick to blend with. */
	public float rolled, rolledBefore, pace, paceBefore, knocked;

	public CartEntity(EntityType<? extends CartEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	@Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(STOPPED, false); b.define(OPEN, false); b.define(KNOCKS, 0); }

	public boolean stopped() { return entityData.get(STOPPED); }
	public boolean open() { return entityData.get(OPEN); }
	public int knocks() { return entityData.get(KNOCKS); }

	void show(int knocks, boolean open) { entityData.set(KNOCKS, knocks); entityData.set(OPEN, open); if (knocks > 0) scared = open ? 50 : 90; }
	void watched() { alone = 0; }
	void speak(String words) { setCustomName(Component.literal(words)); setCustomNameVisible(true); talks = 70; }
	/** One knock per second counts. */
	boolean mayKnock() { if (sinceKnock < 18) return false; sinceKnock = 0; return true; }

	@Override public void tick() {
		super.tick();
		if (!level().isClientSide()) {
			sinceKnock++;
			if (++alone > 40) discard();
			if (talks > 0 && --talks == 0) { setCustomNameVisible(false); setCustomName(null); }
			return;
		}
		Vec3 before = position();
		glide.interpolate();
		rolledBefore = rolled;
		paceBefore = pace;
		float moved = (float) position().subtract(before).horizontalDistance();
		rolled += moved;
		pace += (Math.min(1, moved * 6) - pace) * .3f;
		if (knocked > 0) knocked -= .1f;
		if (moved > .02 && tickCount % 5 == 0) for (int side = -1; side <= 1; side += 2) {
			Vec3 w = position().add(turned(side * .9, 0, -.9));
			level().addParticle(ParticleTypes.POOF, w.x, w.y + .1, w.z, 0, .02, 0);
		}
		if (moved > .02 && tickCount % 16 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.LLAMA_STEP, SoundSource.NEUTRAL, .5f, .9f + random.nextFloat() * .2f, false);
	}

	@Override public void onSyncedDataUpdated(EntityDataAccessor<?> what) { super.onSyncedDataUpdated(what); if (KNOCKS.equals(what) && level().isClientSide()) knocked = 1; }
	@Override public InterpolationHandler getInterpolation() { return glide; }

	/** From the cart's own directions (left, up, ahead) to the world's. */
	private Vec3 turned(double left, double up, double ahead) {
		double a = Math.toRadians(getYRot());
		return new Vec3(left * Math.cos(a) - ahead * Math.sin(a), up, left * Math.sin(a) + ahead * Math.cos(a));
	}

	// ---- driving, on the server ----

	private record Land(ServerLevel level) implements CartPath.Land {
		@Override public int height(int x, int z) { return level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : CartPath.UNKNOWN; }
		@Override public boolean water(int x, int z) { return !level.getFluidState(new BlockPos(x, height(x, z) - 1, z)).isEmpty(); }
		@Override public boolean closed(int x, int z) { return Homes.ownerAt(level, new BlockPos(x, 64, z)).isPresent() || level.getFluidState(new BlockPos(x, height(x, z) - 1, z)).is(FluidTags.LAVA); }
	}

	/** One tick on the road. True if it is stuck for good. */
	boolean drive(ServerLevel level, List<Route.Spot> road, boolean robbed) {
		if (scared > 0) scared--;
		if (quiet > 0) quiet--;
		if (path.isEmpty() || step >= path.size() - 5) plan(level, road);
		if (path.size() < 2) return ++still > 100;
		while (step < path.size() - 1 && Math.hypot(path.get(step).x() + .5 - getX(), path.get(step).z() + .5 - getZ()) < 1.3) step++;
		boolean person = false, thing = false;
		if (tickCount % 3 == 0 || stopped()) { person = somebody(level); thing = !person && blocked(level); }
		boolean halt = scared > 0 && !(robbed && scared < 5) || !robbed && (person || thing) || !robbed && stopped() && waits > 0;
		if (person || thing) {
			if (waits == 0 && !robbed) complain(level);
			waits = Math.max(waits + 1, 1);
			if (thing && waits > PATIENCE) { plan(level, road); waits = 0; }
			else if (person && waits % 120 == 0) complain(level);
			quiet = 25;
		} else if (quiet == 0 || robbed) waits = 0;
		entityData.set(STOPPED, halt);
		double want = halt ? 0 : robbed ? Cart.RUNS : Cart.SPEED;
		speed += Mth.clamp(want - speed, -.02, .004);
		CartPath.Step aim = path.get(Math.min(step + 1, path.size() - 1));
		float yaw = (float) Math.toDegrees(Math.atan2(getX() - aim.x() - .5, aim.z() + .5 - getZ()));
		if (speed > .001) {
			setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -4, 4));
			Vec3 go = turned(0, 0, speed);
			double x = getX() + go.x, z = getZ() + go.z;
			setPos(x, getY() + Mth.clamp(surface(level, x, z) - getY(), -.22, .2), z);
			Vec3 front = turned(0, 0, 1.3);
			double slope = surface(level, x + front.x, z + front.z) - surface(level, x - front.x, z - front.z);
			setXRot(getXRot() + Mth.clamp((float) -Math.toDegrees(Math.atan2(Mth.clamp(slope, -2, 2), 2.6)) - getXRot(), -2, 2));
		}
		if (tickCount % 200 == 0) {
			boolean moved = position().distanceTo(lastSeen) > 1.5 || halt || waits > 0;
			lastSeen = position();
			still = moved ? 0 : still + 1;
			if (still == 1) plan(level, road);
			return still >= 3;
		}
		return false;
	}

	private double surface(ServerLevel level, double x, double z) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		return level.hasChunk(bx >> 4, bz >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) : getY();
	}

	private void plan(ServerLevel level, List<Route.Spot> road) {
		Route.Spot to = Route.along(road, Route.done(road, getX(), getZ()) + REACH - 6);
		path = CartPath.find(new Land(level), Mth.floor(getX()), Mth.floor(getZ()), Mth.floor(to.x()), Mth.floor(to.z()), REACH);
		step = 0;
	}

	/** Somebody stands in front of the llamas, or something with a hard shell, like a boat. */
	private boolean somebody(ServerLevel level) {
		Vec3 a = position().add(turned(0, 0, 2)), b = position().add(turned(0, 0, FRONT + .8));
		AABB box = new AABB(a, b).inflate(.7, 0, .7).expandTowards(0, 2.2, 0);
		return !level.getEntities(this, box, o -> o.isAlive() && !o.isSpectator() && (o instanceof Player || o.canBeCollidedWith(this))).isEmpty();
	}

	/** The road ahead is not as it was when it was chosen: a wall or a hole. */
	private boolean blocked(ServerLevel level) {
		for (int i = step; i < path.size(); i++) {
			CartPath.Step s = path.get(i);
			double far = Math.hypot(s.x() + .5 - getX(), s.z() + .5 - getZ());
			if (far > FRONT + .7) return false;
			int now = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.x(), s.z());
			if (now > s.y() || now < s.y() - 1) return true;
		}
		return false;
	}

	private void complain(ServerLevel level) {
		speak(ANGRY[random.nextInt(ANGRY.length)]);
		level.playSound(null, blockPosition(), SoundEvents.WANDERING_TRADER_NO, SoundSource.NEUTRAL, 1.2f, .9f);
		Vec3 driver = position().add(turned(0, 2.6, 1));
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, driver.x, driver.y, driver.z, 4, .3, .3, .3, 0);
	}

	/** Hitting it means knocking on the lock. */
	@Override public boolean skipAttackInteraction(Entity by) {
		if (by instanceof ServerPlayer p) Cart.knock(this, p);
		return true;
	}

	/** The other mouse button works too. */
	@Override public InteractionResult interact(Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND) Cart.knock(this, p);
		return InteractionResult.SUCCESS;
	}

	@Override public boolean canUsePortal(boolean passenger) { return false; }
	@Override public boolean isPushedByFluid() { return false; }
	@Override public boolean isPickable() { return !isRemoved(); }
	@Override public boolean canBeCollidedWith(Entity other) { return true; }
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
	@Override public boolean shouldRenderAtSqrDistance(double d) { return d < 128 * 128; }
	@Override protected void readAdditionalSaveData(ValueInput in) {}
	@Override protected void addAdditionalSaveData(ValueOutput out) {}
}
