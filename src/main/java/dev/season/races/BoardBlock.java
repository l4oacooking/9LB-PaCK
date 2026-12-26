package dev.season.races;

import com.mojang.serialization.MapCodec;
import dev.season.api.Away;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The best times of a track on a board, two blocks wide and two high, on a wall or on two posts. The part at the lower left knows the times, the other three are only wood.
 * Everybody can take it down like a sign, or friends would be walled in with it; the times are kept with the track. */
public class BoardBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
	/** Right and left are as somebody sees it who reads it. */
	public static final BooleanProperty RIGHT = BooleanProperty.create("right"), WALL = BooleanProperty.create("wall");
	private static final Map<Direction, VoxelShape> HANGING = Shapes.rotateHorizontal(Block.box(0, 0, 13, 16, 16, 16)), STANDING = Shapes.rotateHorizontal(Block.box(0, 0, 6, 16, 16, 10));

	public BoardBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(RIGHT, false).setValue(WALL, true));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(BoardBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF, RIGHT, WALL); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (s.getValue(WALL) ? HANGING : STANDING).get(s.getValue(FACING)); }

	static boolean lower(BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER; }
	private static boolean knows(BlockState s) { return lower(s) && !s.getValue(RIGHT); }
	/** From the left part to the right one. */
	public static Direction side(BlockState s) { return s.getValue(FACING).getCounterClockWise(); }

	/** The part that knows the times, for any part. */
	static BoardEntity entity(Level level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (!(s.getBlock() instanceof BoardBlock)) return null;
		if (!lower(s)) pos = pos.below();
		if (s.getValue(RIGHT)) pos = pos.relative(side(s).getOpposite());
		return level.getBlockEntity(pos) instanceof BoardEntity b ? b : null;
	}

	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return knows(s) ? new BoardEntity(pos, s) : null; }
	@Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return level.isClientSide() || !knows(s) ? null : createTickerHelper(type, Races.BOARD_ENTITY, (l, pos, state, b) -> b.tick());
	}

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		if (c.getPlayer() instanceof ServerPlayer p && Away.is(p)) return null;
		Direction face = c.getClickedFace();
		BlockState s = face.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING, face) : defaultBlockState().setValue(WALL, false).setValue(FACING, c.getHorizontalDirection().getOpposite());
		BlockPos at = c.getClickedPos();
		// The block one points at is the left one, or the right one if there is only room on the other side.
		if (free(c, at.above()) && free(c, at.relative(side(s))) && free(c, at.relative(side(s)).above())) return s;
		Direction left = side(s).getOpposite();
		return free(c, at.above()) && free(c, at.relative(left)) && free(c, at.relative(left).above()) ? s.setValue(RIGHT, true) : null;
	}
	private static boolean free(BlockPlaceContext c, BlockPos pos) { return c.getLevel().isInsideBuildHeight(pos.getY()) && c.getLevel().getBlockState(pos).canBeReplaced(c) && c.getLevel().getWorldBorder().isWithinBounds(pos); }

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, s, by, stack);
		if (level.isClientSide()) return;
		BlockPos beside = pos.relative(s.getValue(RIGHT) ? side(s).getOpposite() : side(s));
		// Without telling the neighbours until all four are there, or the first ones would fall apart again.
		level.setBlock(beside, s.cycle(RIGHT), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		level.setBlock(pos.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		level.setBlock(beside.above(), s.cycle(RIGHT).setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		if (by instanceof ServerPlayer p && entity(level, pos) instanceof BoardEntity b) b.hang(p);
	}

	/** If one part goes, all go. */
	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos beside, BlockState neighbour, RandomSource random) {
		boolean mate = side == (lower(s) ? Direction.UP : Direction.DOWN) || side == (s.getValue(RIGHT) ? side(s).getOpposite() : side(s));
		return mate && !neighbour.is(this) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, level, ticks, pos, side, beside, neighbour, random);
	}

	/** In creative no board falls down, whichever part is hit. */
	@Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
		if (!level.isClientSide() && player.preventsBlockDrops() && !knows(s) && entity(level, pos) instanceof BoardEntity b) {
			BlockPos at = b.getBlockPos();
			level.setBlock(at, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
			level.levelEvent(player, 2001, at, Block.getId(s));
		}
		return super.playerWillDestroy(level, pos, s, player);
	}

	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return stack.getItem() instanceof BookItem ? InteractionResult.PASS : super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer p && entity(level, pos) instanceof BoardEntity b) b.read(p);
		return InteractionResult.SUCCESS;
	}
}
