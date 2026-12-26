package dev.season.phone;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Right-click opens the phone. Everybody gets one on their first join; the phone key works without holding it. */
public final class PhoneItem extends Item {
	/** Set by the client. */
	public static Runnable open = () -> {};

	public PhoneItem(Properties properties) { super(properties); }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) open.run();
		return InteractionResult.SUCCESS;
	}
}
