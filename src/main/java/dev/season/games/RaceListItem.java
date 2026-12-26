package dev.season.games;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** What to find in an item race, on a clipboard. Right-click shows it large, with pictures and how to make things. */
public final class RaceListItem extends Item {
	/** Set by the client. */
	public static Runnable open = () -> {};

	public RaceListItem(Properties p) { super(p); }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) open.run();
		return InteractionResult.SUCCESS;
	}
}
