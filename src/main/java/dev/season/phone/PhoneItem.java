package dev.season.phone;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The picture of the phone. The phone itself has a place of its own on the screen and is no thing to carry. In worlds from before that, the old ones leave the pockets by themselves. */
public final class PhoneItem extends Item {
	public PhoneItem(Properties properties) { super(properties); }

	@Override public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, EquipmentSlot slot) { if (holder instanceof Player) stack.setCount(0); }
}
