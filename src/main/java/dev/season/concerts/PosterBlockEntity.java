package dev.season.concerts;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Knows which tour it advertises: 0 = whatever concert comes next. */
public final class PosterBlockEntity extends BlockEntity {
	private UUID owner;
	private int tour;

	public PosterBlockEntity(BlockPos pos, BlockState s) { super(Concerts.POSTER_ENTITY, pos, s); }

	public int tour() { return tour; }
	public boolean owns(UUID player) { return player.equals(owner); }
	void owner(UUID player) { owner = player; changed(); }
	void tour(int id) { tour = id; changed(); }
	private void changed() { setChanged(); if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }

	@Override protected void saveAdditional(ValueOutput out) { super.saveAdditional(out); out.storeNullable("owner", UUIDUtil.STRING_CODEC, owner); out.putInt("tour", tour); }
	@Override protected void loadAdditional(ValueInput in) { super.loadAdditional(in); owner = in.read("owner", UUIDUtil.STRING_CODEC).orElse(null); tour = in.getIntOr("tour", 0); }
	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
