package dev.season.missions;

import dev.season.api.Homes;
import dev.season.api.Players;
import java.util.Objects;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The words on a home sign or a town stone. */
public class PlateBlockEntity extends BlockEntity {
	private UUID owner;
	private String title = "", line = "";
	private boolean current, open;

	public PlateBlockEntity(BlockPos pos, BlockState state) { super(Missions.PLATE, pos, state); }

	/** Who lives here; null for a town stone and for a sign nobody has put up. */
	public UUID owner() { return owner; }
	/** The owner's or the town's name. */
	public String title() { return title; }
	/** What the owner calls the house. */
	public String line() { return line; }
	/** False once a newer one has taken its place. */
	public boolean current() { return current; }
	/** Whether the owner of a home lets others put up their signs on this land. */
	public boolean open() { return open; }

	GlobalPos here() { return GlobalPos.of(level.dimension(), worldPosition); }

	void owner(UUID player) { owner = player; refresh(); }

	/** Works out again what is written here and whether it still counts. */
	void refresh() {
		if (!(level instanceof ServerLevel l)) return;
		if (!work(l)) return;
		setChanged();
		l.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	private boolean work(ServerLevel l) {
		String oldTitle = title, oldLine = line;
		boolean was = current, wasOpen = open;
		current = Places.counts(l.getServer(), this);
		open = current && owner != null && Places.open(l.getServer(), owner);
		if (owner != null) {
			title = Players.name(l.getServer(), owner);
			if (current) line = Places.house(l.getServer(), owner);
		} else if (current) title = Places.town(l.getServer()).name();
		return was != current || wasOpen != open || !oldTitle.equals(title) || !Objects.equals(oldLine, line);
	}

	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel l) Places.removed(l.getServer(), this);
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.storeNullable("owner", UUIDUtil.STRING_CODEC, owner);
		out.putString("title", title);
		out.putString("line", line);
		out.putBoolean("current", current);
		out.putBoolean("open", open);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		owner = in.read("owner", UUIDUtil.STRING_CODEC).orElse(null);
		title = in.getStringOr("title", "");
		line = in.getStringOr("line", "");
		current = in.getBooleanOr("current", false);
		open = in.getBooleanOr("open", false);
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
