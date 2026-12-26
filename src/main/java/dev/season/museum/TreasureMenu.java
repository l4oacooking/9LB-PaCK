package dev.season.museum;

import dev.season.api.Away;
import dev.season.api.MoneyBags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The inside of a treasure chest while it is not locked. It opens as a vanilla chest of three rows, because the game only lets its own code register new kinds of menus;
 * the player's game then puts its own in place of it, see {@link MuseumNet.Chest}.
 */
public final class TreasureMenu extends AbstractContainerMenu {
	/** Where the slots are, from the corner of the menu; the screen draws around them. */
	public static final int LEFT = 25, STOCK_TOP = 44, BAG_TOP = 137;

	public final BlockPos pos;
	private final TreasureEntity chest;

	/** In the player's game: the server fills the slots. */
	public TreasureMenu(int id, Inventory bag, BlockPos pos) { this(id, bag, pos, new SimpleContainer(TreasureEntity.SLOTS), null); }
	TreasureMenu(int id, Inventory bag, TreasureEntity chest) { this(id, bag, chest.getBlockPos(), chest.stock(), chest); }

	private TreasureMenu(int id, Inventory bag, BlockPos pos, Container stock, TreasureEntity chest) {
		super(MenuType.GENERIC_9x3, id);
		this.pos = pos;
		this.chest = chest;
		for (int i = 0; i < TreasureEntity.SLOTS; i++) addSlot(new Slot(stock, i, LEFT + i % 9 * 18, STOCK_TOP + i / 9 * 18) {
			// Buried in the same moment it would be out of everybody's reach.
			@Override public boolean mayPlace(ItemStack s) { return !MoneyBags.is(s); }
		});
		addStandardInventorySlots(bag, LEFT, BAG_TOP);
	}

	/** Null in the player's game. */
	TreasureEntity chest() { return chest; }

	@Override public boolean stillValid(Player player) {
		if (chest == null) return true;
		return player.isAlive() && !chest.isRemoved() && chest.hunt() == 0 && chest.mine(player) && player.level() == chest.getLevel() && player.isWithinBlockInteractionRange(pos, 4) && !(player instanceof ServerPlayer p && Away.is(p));
	}

	@Override public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) return ItemStack.EMPTY;
		ItemStack stack = slot.getItem(), before = stack.copy();
		boolean out = index < TreasureEntity.SLOTS;
		if (!(out ? moveItemStackTo(stack, TreasureEntity.SLOTS, slots.size(), true) : moveItemStackTo(stack, 0, TreasureEntity.SLOTS, false))) return ItemStack.EMPTY;
		if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
		if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
		slot.onTake(player, stack);
		return before;
	}

	@Override public void removed(Player player) {
		super.removed(player);
		if (chest != null && !chest.isRemoved() && chest.hunt() == 0) player.level().playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, .6f, .9f);
	}
}
