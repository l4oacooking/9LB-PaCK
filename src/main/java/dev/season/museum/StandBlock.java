package dev.season.museum;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A place for one thing in the museum: a pedestal, a glass case or a frame on the wall. */
public final class StandBlock extends BaseEntityBlock {
	public enum Look {
		PEDESTAL("pedestal", Shapes.or(Block.box(1, 0, 1, 15, 3, 15), Block.box(3, 3, 3, 13, 13, 13), Block.box(1, 13, 1, 15, 16, 15))),
		CASE("glass case", Shapes.block()),
		FRAME("frame", Block.box(0, 0, 13, 16, 16, 16));
		/** For the app: "on the pedestal". */
		public final String title;
		private final Map<Direction, VoxelShape> shapes;
		Look(String title, VoxelShape north) { this.title = title; shapes = Shapes.rotateHorizontal(north); }
	}

	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	/** Opens the menu with everything about the thing. Set by the client. */
	public static Consumer<BlockPos> open = pos -> {};

	public final Look look;

	public StandBlock(Look look, Properties p) {
		super(p);
		this.look = look;
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p -> new StandBlock(look, p)); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new StandEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return look.shapes.get(s.getValue(FACING)); }
	@Override protected boolean propagatesSkylightDown(BlockState s) { return true; }
	@Override protected boolean isPathfindable(BlockState s, PathComputationType type) { return false; }
	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		// A frame hangs on the wall that was clicked.
		boolean wall = look == Look.FRAME && c.getClickedFace().getAxis().isHorizontal();
		return defaultBlockState().setValue(FACING, wall ? c.getClickedFace() : c.getHorizontalDirection().getOpposite());
	}

	/** While something is on it, only whoever brought that can break it. */
	@Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof StandEntity be && !be.item().isEmpty() && be.owner() != null && !be.mine(player) ? 0 : super.getDestroyProgress(state, player, level, pos);
	}

	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof StandEntity be) || !be.item().isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (player instanceof ServerPlayer p) p.displayClientMessage(Component.literal(Halls.put(p, be, stack)), true);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) open.accept(pos);
		return InteractionResult.SUCCESS;
	}
}
