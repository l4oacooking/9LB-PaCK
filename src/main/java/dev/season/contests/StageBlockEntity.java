package dev.season.contests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The name on a stage plate. */
public final class StageBlockEntity extends BlockEntity {
	private String name = "Stage";

	public StageBlockEntity(BlockPos pos, BlockState state) { super(Contests.STAGE_ENTITY, pos, state); }

	public String name() { return name; }
	void name(String to) {
		name = to;
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel l) Stages.gone(l.getServer(), GlobalPos.of(l.dimension(), pos.immutable()));
	}

	@Override protected void saveAdditional(ValueOutput out) { super.saveAdditional(out); out.putString("name", name); }
	@Override protected void loadAdditional(ValueInput in) { super.loadAdditional(in); name = in.getStringOr("name", "Stage"); }
	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
