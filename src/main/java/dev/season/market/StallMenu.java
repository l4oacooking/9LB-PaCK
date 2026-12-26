package dev.season.market;

import dev.season.api.Away;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The owner fills the stall here, with real slots like a chest. The price travels in messages of its own.
 * It opens as a vanilla chest of three rows, because the game only lets its own code register new kinds; the player's game then puts its own menu in place of it, see {@link MarketNet.Stock}.
 */
public final class StallMenu extends AbstractContainerMenu {
	/** Where the slots are, from the corner of the menu; the screen draws around them. */
	public static final int LEFT = 25, STOCK_TOP = 88, BAG_TOP = 147;

	public final BlockPos pos;
	private final Container stock;
	private final StallEntity stall;
	private final Player viewer;
	private ItemStack compared = ItemStack.EMPTY;
	private final ItemStack kindBefore;
	private final int countBefore;

	/** In the player's game: the server fills the slots. */
	public StallMenu(int id, Inventory bag, BlockPos pos) { this(id, bag, pos, new SimpleContainer(StallEntity.SLOTS), null); }
	StallMenu(int id, Inventory bag, StallEntity stall) { this(id, bag, stall.getBlockPos(), stall.stock(), stall); }

	private StallMenu(int id, Inventory bag, BlockPos pos, Container stock, StallEntity stall) {
		super(MenuType.GENERIC_9x3, id);
		viewer = bag.player;
		this.pos = pos;
		this.stock = stock;
		this.stall = stall;
		kindBefore = stall == null ? ItemStack.EMPTY : stall.kind();
		countBefore = stall == null ? 0 : stall.count();
		for (int i = 0; i < StallEntity.SLOTS; i++) addSlot(new Slot(stock, i, LEFT + i % 9 * 18, STOCK_TOP + i / 9 * 18) {
			@Override public boolean mayPlace(ItemStack stack) { return StallEntity.fits(container, getContainerSlot(), stack); }
		});
		addStandardInventorySlots(bag, LEFT, BAG_TOP);
	}

	/** Null in the player's game. */
	StallEntity stall() { return stall; }

	@Override public boolean stillValid(Player player) {
		if (stall == null) return true;
		return player.isAlive() && !stall.isRemoved() && stall.mine(player) && player.level() == stall.getLevel() && player.isWithinBlockInteractionRange(pos, 4) && !(player instanceof ServerPlayer p && Away.is(p));
	}

	@Override public void broadcastChanges() {
		super.broadcastChanges();
		if (stall == null || stall.kind() == compared || !(viewer instanceof ServerPlayer p)) return;
		compared = stall.kind();
		Stalls.compare(p, stall);
	}

	@Override public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) return ItemStack.EMPTY;
		ItemStack stack = slot.getItem(), before = stack.copy();
		boolean out = index < StallEntity.SLOTS;
		if (!(out ? moveItemStackTo(stack, StallEntity.SLOTS, slots.size(), true) : moveItemStackTo(stack, 0, StallEntity.SLOTS, false))) return ItemStack.EMPTY;
		if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
		if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
		slot.onTake(player, stack);
		return before;
	}

	@Override public void removed(Player player) {
		super.removed(player);
		if (stall != null && player instanceof ServerPlayer p && !stall.isRemoved() && stall.count() > (stall.kind() == kindBefore ? countBefore : 0)) Stalls.filled(p, stall);
	}
}
