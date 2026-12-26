package dev.season.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The crate from the sky, as everybody sees it. It is never saved: {@link Crash} knows everything and puts a new one there when the land is loaded. */
public final class CrateEntity extends Entity {
	/** So near one has to be for the lock to turn. */
	public static final double BESIDE = 3.4;
	private static final EntityDataAccessor<Integer> LOCK = SynchedEntityData.defineId(CrateEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> RIVALS = SynchedEntityData.defineId(CrateEntity.class, EntityDataSerializers.BOOLEAN), OPEN = SynchedEntityData.defineId(CrateEntity.class, EntityDataSerializers.BOOLEAN);
	/** On the server: ticks since {@link Crash} last looked after it. */
	private int alone;
	/** On the client: how far the lid is open, 0 to 1, and the same one tick before. */
	public float lid, lidBefore;

	public CrateEntity(EntityType<? extends CrateEntity> type, Level level) { super(type, level); }

	@Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(LOCK, 0); b.define(RIVALS, false); b.define(OPEN, false); }

	/** 0 to 1. */
	public float lock() { return entityData.get(LOCK) / (float) Lock.NEEDED; }
	/** Seconds until it opens. */
	public int seconds() { return (Lock.NEEDED - entityData.get(LOCK) + 19) / 20; }
	/** More than one person is at the lock, so nothing moves. */
	public boolean rivals() { return entityData.get(RIVALS); }
	public boolean open() { return entityData.get(OPEN); }

	void show(int lock, boolean rivals, boolean open) {
		alone = 0;
		// Every tick would be a message to everybody around.
		if (Math.abs(lock - entityData.get(LOCK)) >= 5 || lock == 0 || lock == Lock.NEEDED) entityData.set(LOCK, lock);
		entityData.set(RIVALS, rivals);
		entityData.set(OPEN, open);
	}

	@Override public void tick() {
		super.tick();
		if (level().isClientSide()) { smoke(); return; }
		if (++alone > 40) { discard(); return; }
		applyGravity();
		move(MoverType.SELF, getDeltaMovement());
		setDeltaMovement(0, onGround() ? 0 : getDeltaMovement().y * .98, 0);
	}

	private void smoke() {
		lidBefore = lid;
		lid = Math.clamp(lid + (open() ? .08f : -.08f), 0, 1);
		Level l = level();
		if (tickCount % 4 == 0) l.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, getX() + (random.nextDouble() - .5) * .7, getY() + 1.1, getZ() + (random.nextDouble() - .5) * .7, 0, .09, 0);
		if (random.nextInt(3) == 0) l.addParticle(ParticleTypes.SMALL_FLAME, getX() + (random.nextDouble() - .5) * 1.5, getY() + .1, getZ() + (random.nextDouble() - .5) * 1.5, 0, .01, 0);
		if (random.nextInt(24) == 0) l.addParticle(ParticleTypes.LAVA, getX(), getY() + .4, getZ(), 0, 0, 0);
		if (random.nextInt(30) == 0) l.playLocalSound(getX(), getY(), getZ(), SoundEvents.CAMPFIRE_CRACKLE, net.minecraft.sounds.SoundSource.BLOCKS, 1, .8f, false);
	}

	@Override protected double getDefaultGravity() { return .04; }

	@Override public InteractionResult interact(Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p && !open()) {
			p.level().playSound(null, blockPosition(), SoundEvents.CHEST_LOCKED, net.minecraft.sounds.SoundSource.BLOCKS, 1, .8f);
			p.displayClientMessage(Component.literal(rivals() ? "The lock only turns for one person at a time." : "Stay beside it for 45 seconds. The lock turns by itself."), true);
		}
		return InteractionResult.SUCCESS;
	}

	@Override public boolean canUsePortal(boolean passenger) { return false; }
	@Override public boolean isPushedByFluid() { return false; }
	@Override public boolean isPickable() { return !isRemoved(); }
	@Override public boolean canBeCollidedWith(Entity other) { return true; }
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
	@Override public boolean shouldRenderAtSqrDistance(double d) { return d < 160 * 160; }
	@Override protected void readAdditionalSaveData(ValueInput in) {}
	@Override protected void addAdditionalSaveData(ValueOutput out) {}
}
