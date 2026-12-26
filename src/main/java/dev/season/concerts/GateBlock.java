package dev.season.concerts;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A brass turnstile for a cinema or a club. {@code FACING} is the side where one pays. The barrier in the middle is only there for those who may not pass,
 * and it is as high as a fence above the gate, so it cannot be jumped.
 */
public final class GateBlock extends TallBlock {
	private static final VoxelShape CASES = Shapes.or(Block.box(0, 0, 0, 2, 16, 16), Block.box(14, 0, 0, 16, 16, 16));
	private static final Map<Direction, VoxelShape> SIDES = Shapes.rotateHorizontal(CASES),
		LOW = Shapes.rotateHorizontal(Shapes.or(CASES, Block.box(2, 0, 7, 14, 16, 9))), HIGH = Shapes.rotateHorizontal(Shapes.or(CASES, Block.box(2, 0, 7, 14, 24, 9))),
		LOW_SEEN = Shapes.rotateHorizontal(Shapes.or(CASES, Block.box(2, 6, 5, 14, 16, 11))), HIGH_SEEN = Shapes.rotateHorizontal(Shapes.or(CASES, Block.box(2, 13, 6, 14, 16, 10)));

	public GateBlock(Properties p) { super(p); }

	/** What the gate at this block knows, from either half. Null if something is broken. */
	public static GateBlockEntity gate(BlockGetter level, BlockPos pos, BlockState s) { return level.getBlockEntity(foot(pos, s)) instanceof GateBlockEntity g ? g : null; }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) { return placed(c.getLevel(), c.getClickedPos(), c, c.getHorizontalDirection().getOpposite()); }
	@Override protected void placedBy(Level level, BlockPos pos, Player player) {
		if (level.getBlockEntity(pos) instanceof GateBlockEntity g) g.owner(player.getUUID());
		if (player instanceof ServerPlayer p) Tours.say(p, "Free for everybody. Right-click the gate to set a price.", false);
	}

	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (lower(s) ? LOW_SEEN : HIGH_SEEN).get(s.getValue(FACING)); }
	@Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		boolean open = c instanceof EntityCollisionContext e && e.getEntity() != null && gate(level, pos, s) instanceof GateBlockEntity g && g.open(e.getEntity());
		return (open ? SIDES : lower(s) ? LOW : HIGH).get(s.getValue(FACING));
	}
	@Override protected VoxelShape getVisualShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return Shapes.empty(); }
	@Override protected boolean isPathfindable(BlockState s, PathComputationType type) { return false; }
	/** Nobody but the owner gets even a crack into it. */
	@Override protected float getDestroyProgress(BlockState s, Player player, BlockGetter level, BlockPos pos) {
		GateBlockEntity g = gate(level, pos, s);
		return g == null || g.owns(player.getUUID()) || g.ownerless() ? super.getDestroyProgress(s, player, level, pos) : 0;
	}

	@Override protected BlockEntity make(BlockPos pos, BlockState s) { return new GateBlockEntity(pos, s); }
	@Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return type == Concerts.GATE_ENTITY ? (l, p, state, be) -> ((GateBlockEntity) be).tick(l) : null;
	}
	/** The player's game asks to pay, so that the price they have seen goes with it. */
	@Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) Concerts.client.gate(foot(pos, s));
		return InteractionResult.SUCCESS;
	}
}
