package dev.season.missions;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A rubber duck. It squeaks, it floats, and sometimes it is part of a secret mission. */
public class RubberDuckBlock extends HorizontalDirectionalBlock implements SimpleWaterloggedBlock {
	public static final BooleanProperty WATER = BlockStateProperties.WATERLOGGED;
	private static final Map<Direction, VoxelShape> ON_LAND = Shapes.rotateHorizontal(Block.box(4.5, 0, 3, 11.5, 9, 13)), IN_WATER = Shapes.rotateHorizontal(Block.box(4.5, 11, 3, 11.5, 20, 13));

	public RubberDuckBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WATER, false));
	}

	@Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(RubberDuckBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, WATER); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (s.getValue(WATER) ? IN_WATER : ON_LAND).get(s.getValue(FACING)); }
	@Override protected FluidState getFluidState(BlockState s) { return s.getValue(WATER) ? Fluids.WATER.getSource(false) : super.getFluidState(s); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(WATER, c.getLevel().getFluidState(c.getClickedPos()).getType() == Fluids.WATER);
	}

	@Override protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos beside, BlockState neighbour, RandomSource random) {
		if (s.getValue(WATER)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		return super.updateShape(s, level, ticks, pos, side, beside, neighbour, random);
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, state, by, stack);
		if (by instanceof ServerPlayer p) Agency.duck(p, pos);
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide()) {
			float pitch = 1.5f + level.getRandom().nextFloat() * .3f;
			level.playSound(null, pos, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.BLOCKS, .5f, 2);
			level.playSound(null, pos, SoundEvents.DOLPHIN_PLAY, SoundSource.BLOCKS, .6f, pitch);
		}
		return InteractionResult.SUCCESS;
	}
}
