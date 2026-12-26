package dev.season.contests;

import com.mojang.serialization.MapCodec;
import dev.season.api.Away;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A plate of walnut and brass on the floor, with a star. Where it lies is a stage. */
public final class StageBlock extends BaseEntityBlock {
	/** Towards the one who put it there, who can read the name. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

	public StageBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(StageBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new StageBlockEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return SHAPE; }
	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		if (c.getPlayer() instanceof ServerPlayer p && Away.is(p)) return null;
		BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
		return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
	}
	@Override protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) { return !level.isEmptyBlock(pos.below()); }
	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at, BlockState other, RandomSource random) {
		return side == Direction.DOWN && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : s;
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
		if (!(level instanceof ServerLevel l) || !(l.getBlockEntity(pos) instanceof StageBlockEntity be)) return;
		be.name(Words.clean(by instanceof Player p ? p.getGameProfile().name() + "'s stage" : "Stage", Words.TITLE));
		Stages.put(l, pos, be.name());
	}

	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return InteractionResult.TRY_WITH_EMPTY_HAND; }
	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) Contests.client.stage(pos.immutable());
		return InteractionResult.SUCCESS;
	}
}
