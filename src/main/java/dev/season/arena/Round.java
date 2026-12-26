package dev.season.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.state.BlockState;

/** One running match of a {@link Game}. The arena calls it; it answers through its {@link Match}. Server thread only. */
public interface Round {
	/** The land is there, the players are not yet. Build what is needed. For big things spread the work: return false to be called again next tick. */
	default boolean prepare() { return true; }

	/** Everybody is in and has their things; the countdown is over. Hand out items and send people to their places with {@link Match#place} in {@link #enter}. */
	default void begin() {}

	/** A player has just come in, before the countdown. They stand on the ground at a spot around the middle, and cannot move until {@link #begin}. */
	default void enter(ServerPlayer player) {}

	/** Every tick while it runs. */
	void tick();

	/**
	 * A player would have died. They are healed and nothing is dropped unless {@link Match#dropItems} is called. Usually {@link Match#out}, or place them again.
	 * @param by what killed them, {@code by.getEntity()} may be a player
	 */
	void died(ServerPlayer player, DamageSource by);

	/** A player has left or lost the connection. They are already taken off the lists. */
	default void left(ServerPlayer player) {}

	/** May this block be broken? Always yes in the engine's own copy unless the round says otherwise. */
	default boolean mayBreak(ServerPlayer player, BlockPos pos, BlockState state) { return true; }
	default boolean mayPlace(ServerPlayer player, BlockPos pos) { return true; }
	/** May these two hurt each other? */
	default boolean mayHurt(ServerPlayer attacker, ServerPlayer victim) { return true; }
	/** The player pressed right-click on a block; true = the round dealt with it. */
	default boolean use(ServerPlayer player, BlockPos pos) { return false; }

	/** Time is over. Call {@link Match#win} or {@link Match#nobodyWins}. */
	void timeUp();
}
