package dev.season.contests;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A panel of a showcase screen. Panels side by side make one large screen, up to 9 wide and 6 high. */
public final class ScreenBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	/** Something is on it, so it gives light. */
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Block.box(0, 0, 12, 16, 16, 16));

	public ScreenBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, false));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(ScreenBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ScreenBlockEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return SHAPES.get(s.getValue(FACING)); }
	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

	/** Against another panel it looks the same way as that one, or walls would be hard to build. */
	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		BlockState beside = c.getLevel().getBlockState(c.getClickedPos().relative(c.getClickedFace().getOpposite()));
		boolean joins = beside.is(this) && c.getClickedFace().getAxis() != beside.getValue(FACING).getAxis();
		return defaultBlockState().setValue(FACING, joins ? beside.getValue(FACING) : c.getHorizontalDirection().getOpposite());
	}

	@Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		super.onPlace(state, level, pos, old, moved);
		if (!old.is(this) && level instanceof ServerLevel l) around(l, pos, state);
	}
	@Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state, level, pos, moved);
		if (!level.getBlockState(pos).is(this)) around(level, pos, state);
	}
	private static void around(ServerLevel level, BlockPos pos, BlockState state) {
		Direction right = Stages.right(state.getValue(FACING));
		for (BlockPos p : new BlockPos[] {pos, pos.relative(right), pos.relative(right.getOpposite()), pos.above(), pos.below()}) Stages.tidy(level, p);
	}

	/** With another panel in the hand one goes on building. */
	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return stack.is(asItem()) ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
	}
	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) Contests.client.screen(pos.immutable());
		return InteractionResult.SUCCESS;
	}
}
