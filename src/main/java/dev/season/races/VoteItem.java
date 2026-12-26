package dev.season.races;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** A sign with stars on it to vote for a plot in a build battle, or the flag that says "I am finished". Only there it does something. */
public final class VoteItem extends Item {
	/** 1 to 5, or 0 for the flag. */
	final int stars;

	VoteItem(int stars, Properties p) { super(p); this.stars = stars; }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p) BuildBattle.pressed(p, stars);
		return InteractionResult.SUCCESS;
	}
}
