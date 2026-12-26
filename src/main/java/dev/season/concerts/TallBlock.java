package dev.season.concerts;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Two blocks high, like a door. Whatever it knows is in the lower half. */
abstract class TallBlock extends Block implements EntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

	protected TallBlock(Properties p) {
		super(p);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF); }
	static boolean lower(BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER; }
	/** Where the lower half is. */
	public static BlockPos foot(BlockPos pos, BlockState s) { return lower(s) ? pos : pos.below(); }

	/** The lower half facing this way, or null if there is no room for the upper one. */
	protected BlockState placed(Level level, BlockPos pos, net.minecraft.world.item.context.BlockPlaceContext c, Direction facing) {
		return pos.getY() < level.getMaxY() && level.getBlockState(pos.above()).canBeReplaced(c) ? defaultBlockState().setValue(FACING, facing) : null;
	}
	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
		level.setBlock(pos.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_ALL);
		if (by instanceof Player p && !level.isClientSide()) placedBy(level, pos, p);
	}
	protected abstract void placedBy(Level level, BlockPos pos, Player player);

	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction way, BlockPos other, BlockState there, RandomSource random) {
		Direction rest = lower(s) ? Direction.UP : Direction.DOWN;
		if (way == rest && (!there.is(this) || there.getValue(HALF) == s.getValue(HALF))) return Blocks.AIR.defaultBlockState();
		return s.canSurvive(level, pos) ? s : Blocks.AIR.defaultBlockState();
	}
	/** In creative the lower half must go without dropping the item. */
	@Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
		if (!level.isClientSide() && player.preventsBlockDrops() && !lower(s) && level.getBlockState(pos.below()).is(this)) level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
		return super.playerWillDestroy(level, pos, s, player);
	}

	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return lower(s) ? make(pos, s) : null; }
	protected abstract BlockEntity make(BlockPos pos, BlockState s);
}
