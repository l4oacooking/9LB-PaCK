package dev.season.workers;

import java.util.EnumSet;
import java.util.UUID;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The body of a {@link Person}. It is never saved: {@link Crew} makes one where the person is right now. At home it lives by itself, and it knows how to walk, climb out of a hole and be offended;
 * for a hole {@link Digging} tells it where to go, and on the way with a player {@link Follow} does.
 */
public final class Worker extends PathfinderMob {
	/** What they are doing, for the picture. */
	public enum Act { STAND, SIT, WORK, CLIMB }

	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT), MOOD = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT),
		ACT = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT), FACE = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT), CLOTH = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> LOADED = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.BOOLEAN);

	/** They walk about so far from their place. Somebody who is farther away than STRAY was moved, or comes back from work, and goes home first. */
	private static final int STROLL = 6, STRAY = 11;

	/** Who this is; null for one that was summoned by hand, and those go away. */
	UUID person;
	/** Is at home right now: sits, strolls and looks at people. Else somebody tells them where to go. */
	boolean idle;
	Vec3 home;
	/** What they are getting for somebody, or null. */
	private Item busy;
	private boolean returning;
	private int workFrom, workTo;
	int lastHit = -100;
	private int faceTicks;
	private Vec3 to;
	private double best;
	private int stuck;
	private boolean climbing;
	private Player listenTo;
	private int listenUntil;

	public Worker(EntityType<? extends Worker> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		getNavigation().setCanFloat(true);
		for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0);
	}

	public static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
	}

	@Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(LOOK, 0).define(MOOD, Mood.CALM.ordinal()).define(ACT, 0).define(FACE, 0).define(CLOTH, 0).define(LOADED, false); }

	@Override protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new Stroll());
		goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 7) { @Override public boolean canUse() { return idle && !works() && super.canUse(); } });
		goalSelector.addGoal(4, new RandomLookAroundGoal(this) { @Override public boolean canUse() { return idle && !works() && super.canUse(); } });
	}

	public Trade trade() { return Trade.of(entityData.get(LOOK)); }
	public void trade(Trade t) { entityData.set(LOOK, t.ordinal()); }
	public Face looks() { return Face.of(entityData.get(FACE)); }
	public void looks(Face f) { entityData.set(FACE, f.ordinal()); }
	public Cloth wears() { return Cloth.of(entityData.get(CLOTH)); }
	public void wears(Cloth c) { entityData.set(CLOTH, c.ordinal()); }
	public Mood mood() { return Mood.of(entityData.get(MOOD)); }
	public void mood(Mood m) { entityData.set(MOOD, m.ordinal()); }
	/** A face for a few seconds. */
	void face(Mood m, int ticks) { mood(m); faceTicks = ticks; }
	public Act act() { return Act.values()[Math.clamp(entityData.get(ACT), 0, Act.values().length - 1)]; }
	void act(Act a) { entityData.set(ACT, a.ordinal()); }
	/** Whether they carry a full sack on the back. */
	public boolean loaded() { return entityData.get(LOADED); }
	void loaded(boolean yes) { entityData.set(LOADED, yes); }

	/** Somebody talks to them: they get up, stay where they are and look at them. */
	void listen(Player to) { listenTo = to; listenUntil = tickCount + 10; }
	boolean listens() { return listenTo != null && tickCount < listenUntil && !listenTo.isRemoved(); }

	/** Makes this the body of somebody. */
	void become(Person p) {
		person = p.id();
		trade(p.trade());
		looks(Face.of(p.id(), p.name()));
		wears(Cloth.of(p.id()));
		setCustomName(Component.literal(p.name() + ", " + p.trade().title));
		hold(Crew.tool(p.trade()));
	}

	void hold(ItemStack stack) { if (!ItemStack.isSameItem(getMainHandItem(), stack)) setItemSlot(EquipmentSlot.MAINHAND, stack.copy()); }

	@Override public void tick() {
		super.tick();
		if (level().isClientSide()) return;
		if (person == null || Crew.body(person) != this) { discard(); return; }
		if (faceTicks > 0 && --faceTicks == 0) mood(Mood.CALM);
		if (listens()) { if (returning) halt(); getLookControl().setLookAt(listenTo, 30, 30); return; }
		listenTo = null;
		if (!idle || home == null) return;
		if (position().distanceToSqr(home) > STRAY * STRAY) returning = true;
		if (returning) returning = !go(home, 1, 0.9); else if (busy != null) work();
	}

	/** They have just come back from somewhere and go home before anything else, however near it is. */
	void comesHome() { returning = true; }

	/** They get something for somebody, or are free again if it is null. */
	void busy(Item what) {
		if (what != null && busy == null) { workFrom = tickCount + 30; workTo = workFrom + 60; }
		busy = what;
		if (what != null && act() == Act.SIT) act(Act.STAND);
	}
	private boolean works() { return busy != null && tickCount >= workFrom && tickCount < workTo; }

	/** A small sign of work: now and then they swing their tool at the ground in front of them for some seconds. */
	private void work() {
		if (tickCount >= workTo) { workFrom = tickCount + 80 + random.nextInt(160); workTo = workFrom + 50 + random.nextInt(50); }
		if (!works() || !getNavigation().isDone()) return;
		Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
		getLookControl().setLookAt(getX() + ahead.x, getY() + 0.4, getZ() + ahead.z, 20, 60);
		if ((tickCount - workFrom) % 10 != 0) return;
		SoundType sound = busy instanceof BlockItem b ? b.getBlock().defaultBlockState().getSoundType() : SoundType.GRASS;
		swing(InteractionHand.MAIN_HAND);
		level().playSound(null, getX(), getY(), getZ(), sound.getHitSound(), SoundSource.NEUTRAL, 0.2f, sound.getPitch() * 0.6f);
	}

	/**
	 * One step on the way to a place; call it every tick. True once they are there. They always get there: somebody who has come no nearer for five seconds is simply there, because paid work must not
	 * hang on a fence. While somebody watches they try a little longer.
	 */
	boolean go(Vec3 place, double close, double speed) {
		if (step(place, close, speed)) return true;
		if (stuck <= 100 || stuck <= 160 && (Spots.seen((ServerLevel) level(), position()) || Spots.seen((ServerLevel) level(), place))) return false;
		settle(place);
		halt();
		return true;
	}

	/** They want to go on but come no nearer. */
	boolean stuck() { return stuck > 60; }

	/** The same without any help. */
	boolean step(Vec3 place, double close, double speed) {
		if (position().distanceToSqr(place) <= close * close) { halt(); return true; }
		if (to == null || to.distanceToSqr(place) > 1) { to = place; best = Double.MAX_VALUE; stuck = 0; getNavigation().stop(); }
		double far = position().distanceTo(place);
		if (far < best - 0.4) { best = far; stuck = 0; } else stuck++;
		// Out of a hole they climb straight up the wall, or no hole deeper than one block could ever be left. Once on the wall they hold on until it ends: letting go a step below the rim, they would slide back again and again.
		climbing = horizontalCollision && (climbing || place.y > getY() + 1.2);
		if (place.y > getY() + 1.2 && !getNavigation().isInProgress() || climbing) getMoveControl().setWantedPosition(place.x, place.y, place.z, speed);
		else if ((getNavigation().isDone() || tickCount % 30 == 0) && !getNavigation().moveTo(place.x, place.y, place.z, 1, speed)) getMoveControl().setWantedPosition(place.x, place.y, place.z, speed);
		act(climbing ? Act.CLIMB : Act.STAND);
		return false;
	}

	void halt() { to = null; climbing = false; stuck = 0; getNavigation().stop(); if (act() != Act.SIT) act(Act.STAND); }

	/** Puts them on the nearest free spot. */
	void settle(Vec3 place) {
		Vec3 free = Spots.stand((ServerLevel) level(), BlockPos.containing(place), 3, 3);
		Vec3 at = free == null ? place : free;
		teleportTo(at.x, at.y, at.z);
		setDeltaMovement(Vec3.ZERO);
	}

	/** Little clouds of anger over the head. */
	void steam() { ((ServerLevel) level()).sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 2, getZ(), 5, 0.3, 0.2, 0.3, 0); }

	@Override public boolean onClimbable() { return climbing || super.onClimbable(); }
	@Override public int getMaxFallDistance() { return idle ? 3 : 64; }

	@Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) Talk.open(p, this);
		return InteractionResult.SUCCESS;
	}

	/** Nothing hurts them. Somebody who hits them offends them. */
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null) { Crew.lost(level.getServer(), this); return true; }
		if (source.getEntity() instanceof ServerPlayer p) Crew.hit(this, p);
		return false;
	}

	@Override public boolean isPushable() { return false; }
	@Override protected void doPush(Entity other) {}
	@Override public boolean canBeLeashed() { return false; }
	@Override protected boolean canRide(Entity vehicle) { return false; }
	@Override public boolean canUsePortal(boolean ignorePassenger) { return false; }
	@Override public boolean canBreatheUnderwater() { return true; }
	@Override public boolean isPushedByFluid() { return false; }
	@Override public boolean canFreeze() { return false; }
	@Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
	@Override public boolean canBeSeenAsEnemy() { return false; }
	@Override public boolean ignoreExplosion(Explosion explosion) { return true; }
	@Override public boolean removeWhenFarAway(double distance) { return false; }
	/** However they land, no field gets trampled. */
	@Override protected void checkFallDamage(double y, boolean ground, BlockState state, BlockPos pos) { resetFallDistance(); }
	@Override public boolean causeFallDamage(double distance, float multiplier, DamageSource source) { return false; }

	void sigh(float pitch) { level().playSound(null, getX(), getY(), getZ(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.8f, pitch); }

	/** Life at home: sit there, now and then walk a few steps to a place that can be seen from there, stand there, come back and sit down again. With work to do they do not sit. */
	private final class Stroll extends Goal {
		private int rest;
		private Vec3 goal;

		Stroll() { setFlags(EnumSet.of(Flag.MOVE)); }

		@Override public boolean canUse() { return idle && home != null && !returning && !listens(); }
		@Override public boolean canContinueToUse() { return canUse(); }
		@Override public void start() { rest = reducedTickDelay(200 + random.nextInt(600)); goal = null; rest(); }
		private void rest() { act(busy == null && position().distanceToSqr(home) < 4 ? Act.SIT : Act.STAND); }
		@Override public void stop() { getNavigation().stop(); if (act() == Act.SIT) act(Act.STAND); }

		@Override public void tick() {
			if (goal != null) {
				if (getNavigation().isDone()) {
					goal = null;
					rest = reducedTickDelay(400 + random.nextInt(1200));
					rest();
				}
				return;
			}
			if (--rest > 0 || works()) return;
			boolean back = position().distanceToSqr(home) > 4 && random.nextInt(3) > 0;
			Vec3 next = back ? home : Spots.stand((ServerLevel) level(), BlockPos.containing(home).offset(random.nextInt(2 * STROLL + 1) - STROLL, 0, random.nextInt(2 * STROLL + 1) - STROLL), 2, 3);
			rest = reducedTickDelay(100);
			if (next == null || !back && (!Spots.open((ServerLevel) level(), home, next) || level().getBlockState(BlockPos.containing(next).below()).is(Blocks.FARMLAND))) return;
			act(Act.STAND);
			if (getNavigation().moveTo(next.x, next.y, next.z, 0.6)) goal = next;
		}
	}
}
