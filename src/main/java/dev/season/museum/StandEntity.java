package dev.season.museum;

import dev.season.Season;
import dev.season.api.Give;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The thing on a stand and what is engraved on its brass plate. The plate stays when the thing goes home. */
public final class StandEntity extends BlockEntity {
	/**
	 * @param kind the thing it is about, only to write its name @param who who found it, or who shows it
	 * @param first whether that was the first one of this world @param day the game day of that @param pay what the museum paid for it
	 */
	public record Plate(ItemStack kind, String who, boolean first, int day, long pay) {
		public static final Plate EMPTY = new Plate(ItemStack.EMPTY, "", false, 0, 0);
		/** "Ali, day 3" */
		public String line() { return kind.isEmpty() ? "" : first ? "Found by " + who + ", day " + day : "Shown by " + who; }
	}

	private ItemStack item = ItemStack.EMPTY;
	private UUID owner;
	private Plate plate = Plate.EMPTY;
	/** Eighths of a full turn. */
	private int turn;

	public StandEntity(BlockPos pos, BlockState state) { super(Museum.STAND, pos, state); }

	/** Do not change it; {@link #lift} takes it away. */
	public ItemStack item() { return item; }
	public UUID owner() { return owner; }
	public Plate plate() { return plate; }
	public int turn() { return turn; }
	public boolean mine(Player player) { return player.getUUID().equals(owner); }

	void show(ItemStack one, UUID who, Plate plate) { item = one; owner = who; this.plate = plate; changed(); }
	void engrave(Plate plate) { this.plate = plate; changed(); }
	/** Takes the thing off and returns it. The plate stays. */
	ItemStack lift() { ItemStack was = item; item = ItemStack.EMPTY; owner = null; changed(); return was; }
	void turnOn() { turn = turn + 1 & 7; changed(); }

	private void changed() {
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	/** However the stand goes, by its owner, a command or a Wither: the thing on it goes to whoever brought it, not onto the floor. */
	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (!(level instanceof ServerLevel world) || !Halls.real(world)) return;
		Halls.unlist(world, pos);
		ItemStack was = item;
		item = ItemStack.EMPTY;
		if (was.isEmpty()) return;
		if (owner != null) Give.to(world.getServer(), owner, was); else Block.popResource(world, pos, was);
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		if (!item.isEmpty()) out.store("item", ItemStack.CODEC, item);
		if (owner != null) out.store("owner", UUIDUtil.CODEC, owner);
		if (!plate.kind.isEmpty()) out.store("kind", ItemStack.CODEC, plate.kind);
		out.putString("who", plate.who);
		out.putBoolean("first", plate.first);
		out.putInt("day", plate.day);
		out.putLong("pay", plate.pay);
		out.putInt("turn", turn);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		item = in.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
		plate = new Plate(in.read("kind", ItemStack.CODEC).orElse(ItemStack.EMPTY), in.getStringOr("who", ""), in.getBooleanOr("first", false), in.getIntOr("day", 0), in.getLongOr("pay", 0));
		turn = in.getIntOr("turn", 0) & 7;
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(problemPath(), Season.LOG)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, registries);
			saveAdditional(out);
			return out.buildResult();
		}
	}
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
