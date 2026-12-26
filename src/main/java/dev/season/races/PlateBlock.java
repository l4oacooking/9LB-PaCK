package dev.season.races;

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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One plate of a track. Feet and boats go right through it like through a pressure plate, it needs nothing below it, and in water it swims on top. Its arrows show where the race goes on. */
public class PlateBlock extends HorizontalDirectionalBlock implements SimpleWaterloggedBlock {
	public enum Kind { START, CHECKPOINT, FINISH }

	public static final BooleanProperty WATER = BlockStateProperties.WATERLOGGED;
	/** How high it swims, in pixels. */
	public static final double AFLOAT = 13.5;
	private static final VoxelShape ON_LAND = Block.box(1, 0, 1, 15, 1.5, 15), IN_WATER = Block.box(1, AFLOAT, 1, 15, AFLOAT + 1.5, 15);

	public final Kind kind;

	public PlateBlock(Kind kind, Properties p) {
		super(p);
		this.kind = kind;
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WATER, false));
	}

	@Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(p -> new PlateBlock(kind, p)); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, WATER); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return s.getValue(WATER) ? IN_WATER : ON_LAND; }
	@Override protected FluidState getFluidState(BlockState s) { return s.getValue(WATER) ? Fluids.WATER.getSource(false) : super.getFluidState(s); }
	@Override protected boolean propagatesSkylightDown(BlockState s) { return s.getFluidState().isEmpty(); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		// In a tournament there are no tracks.
		if (c.getPlayer() instanceof ServerPlayer p && Away.is(p)) return null;
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection()).setValue(WATER, c.getLevel().getFluidState(c.getClickedPos()).getType() == Fluids.WATER);
	}

	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos beside, BlockState neighbour, RandomSource random) {
		if (s.getValue(WATER)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		return super.updateShape(s, level, ticks, pos, side, beside, neighbour, random);
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, state, by, stack);
		if (by instanceof ServerPlayer p) Tracks.placed(p, pos, state);
	}

	@Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state, level, pos, moved);
		Tracks.gone(level, pos);
	}

	/** The track book does its own thing with a plate. */
	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return stack.getItem() instanceof BookItem ? InteractionResult.PASS : super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.getOffhandItem().getItem() instanceof BookItem) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) Tracks.press(p, pos, kind);
		return InteractionResult.SUCCESS;
	}
}
