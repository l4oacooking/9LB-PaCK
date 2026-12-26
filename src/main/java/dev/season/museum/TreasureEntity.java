package dev.season.museum;

import dev.season.Season;
import dev.season.api.Give;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A treasure chest: 27 slots, whose it is, and the number of the hunt it is buried for. Nobody's game is told what is inside. */
public final class TreasureEntity extends BlockEntity {
	public static final int SLOTS = 27;

	private final SimpleContainer stock = new SimpleContainer(SLOTS) { @Override public void setChanged() { super.setChanged(); if (!going) TreasureEntity.this.setChanged(); } };
	private UUID owner;
	private String ownerName = "";
	/** 0 = not buried, only the owner can open it. */
	private int hunt;
	private boolean going;

	public TreasureEntity(BlockPos pos, BlockState state) { super(Museum.TREASURE, pos, state); }

	/** Named like this and not a Container, so that hoppers and other machines cannot reach into it. */
	public SimpleContainer stock() { return stock; }
	public UUID owner() { return owner; }
	public String ownerName() { return ownerName; }
	public int hunt() { return hunt; }
	public boolean mine(Player player) { return player.getUUID().equals(owner); }

	void setOwner(UUID who, String name) { owner = who; ownerName = name; changed(); }
	void lock(int hunt) { this.hunt = hunt; look(true); changed(); }
	void unlock(UUID who, String name) { hunt = 0; owner = who; ownerName = name; look(false); changed(); }
	private void look(boolean locked) { if (level != null) level.setBlock(worldPosition, getBlockState().setValue(TreasureBlock.LOCKED, locked), Block.UPDATE_ALL); }

	private void changed() {
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	/** Digging it out is taking it back. What was inside goes to its owner, also if they are far away or offline. */
	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (!(level instanceof ServerLevel world) || !Halls.real(world)) return;
		going = true;
		if (hunt > 0) Hunts.gone(world.getServer(), hunt, GlobalPos.of(world.dimension(), pos.immutable()));
		if (owner == null) { Containers.dropContents(world, pos, stock); return; }
		List<ItemStack> all = stock.removeAllItems();
		all.forEach(s -> Give.to(world.getServer(), owner, s));
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		common(out);
		ContainerHelper.saveAllItems(out, stock.getItems());
	}
	private void common(ValueOutput out) {
		if (owner != null) out.store("owner", UUIDUtil.CODEC, owner);
		out.putString("owner_name", ownerName);
		out.putInt("hunt", hunt);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
		ownerName = in.getStringOr("owner_name", "");
		hunt = in.getIntOr("hunt", 0);
		stock.getItems().clear();
		ContainerHelper.loadAllItems(in, stock.getItems());
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(problemPath(), Season.LOG)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, registries);
			common(out);
			return out.buildResult();
		}
	}
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
