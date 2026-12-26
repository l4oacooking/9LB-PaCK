package dev.season.bank;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The bank counter: below the walnut counter, above it the brass wicket with a lamp. Two blocks high like a door; clicking either one opens the menu. */
public final class CounterBlock extends HorizontalDirectionalBlock {
	public static final EnumProperty<DoubleBlockHalf> HALF = DoorBlock.HALF;
	private static final MapCodec<CounterBlock> CODEC = simpleCodec(CounterBlock::new);
	private static final Map<Direction, VoxelShape> LOWER = Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 2, 16, 14, 15), Block.box(0, 14, 0, 16, 16, 16))),
		UPPER = Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 6, 16, 13, 10), Block.box(0, 13, 5, 16, 16, 11)));

	public CounterBlock(BlockBehaviour.Properties p) {
		super(p);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
	}

	@Override protected MapCodec<CounterBlock> codec() { return CODEC; }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (s.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER).get(s.getValue(FACING)); }
	@Override protected boolean isPathfindable(BlockState s, PathComputationType type) { return false; }

	/** The front looks at whoever places it. */
	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		BlockPos up = c.getClickedPos().above();
		return c.getLevel().isInsideBuildHeight(up.getY()) && c.getLevel().getBlockState(up).canBeReplaced(c) ? defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()) : null;
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) { level.setBlock(pos.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), 3); }

	/** One half does not stay without the other. */
	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos otherPos, BlockState other, RandomSource random) {
		boolean partner = side == (s.getValue(HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN);
		if (partner && !(other.is(this) && other.getValue(HALF) != s.getValue(HALF))) return Blocks.AIR.defaultBlockState();
		return super.updateShape(s, level, ticks, pos, side, otherPos, other, random);
	}

	/** In creative mode the lower half goes first and quietly, or it would drop itself. */
	@Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
		BlockPos below = pos.below();
		if (!level.isClientSide() && player.preventsBlockDrops() && s.getValue(HALF) == DoubleBlockHalf.UPPER && level.getBlockState(below).is(this)) {
			level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
			level.levelEvent(player, 2001, below, Block.getId(s));
		}
		return super.playerWillDestroy(level, pos, s, player);
	}

	@Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer p) Teller.open(p, s.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below());
		return InteractionResult.SUCCESS;
	}

	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
}
