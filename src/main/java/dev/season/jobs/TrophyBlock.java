package dev.season.jobs;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Hangs on a wall as a board, or stands on a plinth. Breaking it gives it back, also when it is blown up. */
public final class TrophyBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final BooleanProperty WALL = BooleanProperty.create("wall");
	private static final VoxelShape STANDING = Shapes.or(Block.box(3, 0, 3, 13, 5, 13), Block.box(4, 5, 4, 12, 13, 12));
	private static final Map<Direction, VoxelShape> HANGING = new EnumMap<>(Map.of(
		Direction.NORTH, Shapes.or(Block.box(2, 0, 14, 14, 16, 16), Block.box(4, 6, 6, 12, 14, 14)), Direction.SOUTH, Shapes.or(Block.box(2, 0, 0, 14, 16, 2), Block.box(4, 6, 2, 12, 14, 10)),
		Direction.WEST, Shapes.or(Block.box(14, 0, 2, 16, 16, 14), Block.box(6, 6, 4, 14, 14, 12)), Direction.EAST, Shapes.or(Block.box(0, 0, 2, 2, 16, 14), Block.box(2, 6, 4, 10, 14, 12))));

	public TrophyBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WALL, true));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(TrophyBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, WALL); }
	@Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TrophyBlockEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return state.getValue(WALL) ? HANGING.get(state.getValue(FACING)) : STANDING; }

	@Override public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		BlockState state = side.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING, side) : defaultBlockState().setValue(WALL, false).setValue(FACING, context.getHorizontalDirection().getOpposite());
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	private static Direction hold(BlockState state) { return state.getValue(WALL) ? state.getValue(FACING).getOpposite() : Direction.DOWN; }

	@Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction to = hold(state);
		BlockPos at = pos.relative(to);
		return to == Direction.DOWN ? Block.canSupportCenter(level, at, Direction.UP) : level.getBlockState(at).isFaceSturdy(level, at, to.getOpposite());
	}

	@Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return direction == hold(state) && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
		if (level.getBlockEntity(pos) instanceof TrophyBlockEntity be) be.set(stack.copyWithCount(1));
	}

	@Override protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return level.getBlockEntity(pos) instanceof TrophyBlockEntity be ? be.stack().copy() : super.getCloneItemStack(level, pos, state, includeData);
	}
}
