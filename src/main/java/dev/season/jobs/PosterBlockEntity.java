package dev.season.jobs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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

public final class PosterBlockEntity extends BlockEntity {
	/**
	 * What is printed on it.
	 *
	 * @param who  empty = nobody is wanted
	 * @param left ticks, in whole minutes
	 * @param over the hunt has ended
	 * @param by   who caught them, empty = they got away
	 */
	public record Face(Optional<UUID> who, String name, long sum, long left, boolean over, String by) {
		public static final Face NOBODY = new Face(Optional.empty(), "", 0, 0, false, "");
		static final Codec<Face> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.optionalFieldOf("who").forGetter(Face::who), Codec.STRING.optionalFieldOf("name", "").forGetter(Face::name),
			Codec.LONG.optionalFieldOf("sum", 0L).forGetter(Face::sum), Codec.LONG.optionalFieldOf("left", 0L).forGetter(Face::left), Codec.BOOL.optionalFieldOf("over", false).forGetter(Face::over),
			Codec.STRING.optionalFieldOf("by", "").forGetter(Face::by)).apply(i, Face::new));
	}

	private Optional<UUID> pinned = Optional.empty();
	private Face face = Face.NOBODY;

	public PosterBlockEntity(BlockPos pos, BlockState state) { super(Jobs.POSTER_ENTITY, pos, state); }

	public Face face() { return face; }
	/** Who stays on it, or empty for always the most wanted one. */
	public Optional<UUID> pinned() { return pinned; }

	void pin(Optional<UUID> who) {
		pinned = who;
		setChanged();
		print();
		// The menu shows who is chosen, even if the picture is the same.
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	void tick() { if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) print(); }

	/** Prints it anew if something has changed. */
	void print() {
		if (!(level instanceof ServerLevel server)) return;
		Face now = Bounties.face(server.getServer(), pinned);
		if (now.equals(face)) return;
		face = now;
		setChanged();
		level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		pinned.ifPresent(u -> out.store("pinned", UUIDUtil.CODEC, u));
		out.store("face", Face.CODEC, face);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		pinned = in.read("pinned", UUIDUtil.CODEC);
		face = in.read("face", Face.CODEC).orElse(Face.NOBODY);
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
