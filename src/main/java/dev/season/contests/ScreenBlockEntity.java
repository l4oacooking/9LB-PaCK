package dev.season.contests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** One panel of a showcase screen. The one in the lower left corner knows the picture of the whole screen. */
public final class ScreenBlockEntity extends BlockEntity {
	/** How long a player's game believes that the wall has not changed. */
	private static final int LOOK_AGAIN = 10;
	private Slide own, live;
	private Wall.Area area;
	private long looked;

	public ScreenBlockEntity(BlockPos pos, BlockState state) { super(Contests.SCREEN_ENTITY, pos, state); }

	/** What somebody has put here. */
	public Slide own() { return own; }
	/** What the show puts here while it runs. Never saved, so no show can get stuck on a wall. */
	public Slide live() { return live; }
	/** What can be seen, or null. */
	public Slide shown() { return live != null ? live : own; }

	void own(Slide s) { if (s == null ? own != null : !s.same(own)) { own = s; setChanged(); send(); } }
	void live(Slide s) {
		if (level instanceof ServerLevel l) Stages.live(l.getServer(), this, s != null);
		if (s == null ? live != null : !s.same(live)) { live = s; send(); }
	}
	private void send() { if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); }

	/** The screen as seen from this panel, for drawing it every frame. */
	public Wall.Area area() {
		long now = level.getGameTime();
		if (area == null || now < looked || now - looked >= LOOK_AGAIN) { area = Stages.area(level, worldPosition); looked = now; }
		return area;
	}

	/** Before a panel goes, its picture moves to another panel of the same screen. */
	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (shown() == null || !(level instanceof ServerLevel)) return;
		Direction front = state.getValue(ScreenBlock.FACING), right = Stages.right(front);
		for (BlockPos to : new BlockPos[] {pos.relative(right), pos.above(), pos.relative(right.getOpposite()), pos.below()})
			if (Stages.panel(level, to, front) && level.getBlockEntity(to) instanceof ScreenBlockEntity next && next.shown() == null) {
				next.own(own);
				next.live(live);
				return;
			}
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.storeNullable("slide", Slide.CODEC, own);
	}
	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		own = in.read("slide", Slide.CODEC).orElse(null);
	}

	/** Players are told what can be seen, so in their games it is always {@link #own}. */
	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
		out.storeNullable("slide", Slide.CODEC, shown());
		return out.buildResult();
	}
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
