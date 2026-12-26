package dev.season.api;

import dev.season.Season;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The bags of the money cart (part {@code events}). They have to be carried to a bank counter on foot: nothing may store them, hide them or bring somebody away who has one. */
public final class MoneyBags {
	private static final Identifier ID = Season.id("events_money_bag");

	private MoneyBags() {}

	public static boolean is(ItemStack stack) { return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ID); }

	/** Also when they hold it with the mouse in a menu. */
	public static boolean carries(ServerPlayer player) {
		if (is(player.containerMenu.getCarried())) return true;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (is(player.getInventory().getItem(i))) return true;
		return false;
	}
}
