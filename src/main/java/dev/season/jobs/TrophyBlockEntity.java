package dev.season.jobs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Keeps the trophy exactly as it was in the hand. */
public final class TrophyBlockEntity extends BlockEntity {
	private ItemStack stack = ItemStack.EMPTY;

	public TrophyBlockEntity(BlockPos pos, BlockState state) { super(Jobs.TROPHY_ENTITY, pos, state); }

	/** Never empty: a trophy that was set by a command is one without a name. */
	public ItemStack stack() { return stack.isEmpty() ? new ItemStack(Jobs.TROPHY_ITEM) : stack; }

	public void set(ItemStack trophy) {
		stack = trophy;
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level != null) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack().copy());
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		if (!stack.isEmpty()) out.store("trophy", ItemStack.CODEC, stack);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		stack = in.read("trophy", ItemStack.CODEC).orElse(ItemStack.EMPTY);
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
