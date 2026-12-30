package dev.season.market;

import com.mojang.serialization.MapCodec;
import dev.season.api.Give;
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
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A shop item: what somebody sells, standing free on a block, at a wall or under a ceiling, with nothing around it. Players build the shop themselves.
 * The block only keeps the place; the thing is drawn by the player's game. Stock, price and owner are in the same {@link StallEntity} as those of a stall. It needs no block to hold on to, so nobody can make it fall.
 */
public final class DisplayBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
	public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
	/** Where its front looks, in 16 steps from south over west, as with signs. At a wall only every fourth. */
	public static final IntegerProperty TURN = BlockStateProperties.ROTATION_16;
	public static final BooleanProperty WET = BlockStateProperties.WATERLOGGED;

	// The player's game knows the thing and has a box that fits it. These are for the server, which does not draw.
	private static final VoxelShape FLOOR = Block.box(3, 0, 3, 13, 10, 13), CEILING = Block.box(3, 6, 3, 13, 16, 13);
	private static final Map<Direction, VoxelShape> WALL = Shapes.rotateHorizontal(Block.box(3, 3, 10, 13, 13, 16));

	public DisplayBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.FLOOR).setValue(TURN, 0).setValue(WET, false));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(DisplayBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACE, TURN, WET); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new StallEntity(pos, state); }
	@Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
	@Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(TURN, rotation.rotate(state.getValue(TURN), 16)); }
	@Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.setValue(TURN, mirror.mirror(state.getValue(TURN), 16)); }

	public static float yaw(BlockState state) { return state.getValue(TURN) * 22.5f; }

	@Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (level.getBlockEntity(pos) instanceof StallEntity be && be.seen != null) return be.seen.outline();
		return switch (state.getValue(FACE)) { case FLOOR -> FLOOR; case CEILING -> CEILING; case WALL -> WALL.get(Direction.from2DDataValue(state.getValue(TURN) / 4)); };
	}

	// ---- putting it down and taking it away ----

	@Override public BlockState getStateForPlacement(BlockPlaceContext context) {
		// On grass that gives way it stands on the ground, whatever side of the grass was clicked.
		Direction side = context.replacingClickedOnBlock() ? Direction.UP : context.getClickedFace();
		BlockState s = defaultBlockState().setValue(WET, context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER));
		if (side.getAxis().isHorizontal()) return s.setValue(FACE, AttachFace.WALL).setValue(TURN, RotationSegment.convertToSegment(side));
		return s.setValue(FACE, side == Direction.UP ? AttachFace.FLOOR : AttachFace.CEILING).setValue(TURN, RotationSegment.convertToSegment(context.getRotation() + 180));
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		if (!level.isClientSide() && placer instanceof Player p && level.getBlockEntity(pos) instanceof StallEntity be) be.setOwner(p.getUUID(), p.getGameProfile().name());
	}

	@Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) { return Stalls.mayBreak(player, level, pos, state) ? super.getDestroyProgress(state, player, level, pos) : 0; }

	/** Straight into the pockets, like the stock, see {@link StallEntity#preRemoveSideEffects}. In a tournament that would wait for them at home, so there it falls down like any other block. Not called in creative. */
	@Override public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity be, ItemStack tool) {
		super.playerDestroy(level, player, pos, state, be, tool);
		if (!Stalls.real(level)) popResource(level, pos, new ItemStack(this)); else if (player instanceof ServerPlayer p) Give.to(p, new ItemStack(this));
	}

	// ---- water ----

	@Override protected FluidState getFluidState(BlockState state) { return state.getValue(WET) ? Fluids.WATER.getSource(false) : super.getFluidState(state); }

	@Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (state.getValue(WET)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
	}

	// ---- using ----

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return Stalls.use(state, level, pos, player); }
}
