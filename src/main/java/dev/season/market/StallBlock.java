package dev.season.market;

import com.mojang.serialization.MapCodec;
import dev.season.api.Away;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A market stall, two blocks high: a counter with the goods on it and an awning above. The counter keeps everything, the upper half only passes clicks on. */
public final class StallBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
	/** Of the awning; the owner changes it with a dye. */
	public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
	/** Opens the menu for buying. Set by the client. */
	public static Consumer<BlockPos> open = pos -> {};

	private static final Map<Direction, VoxelShape>
		LOWER = Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 0, 16, 13, 16), Block.box(1, 13, 2, 15, 16, 15))),
		UPPER = Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 14, 2, 14, 16), Block.box(14, 0, 14, 16, 14, 16), Block.box(1, 0, 7, 15, 5, 14), Block.box(0, 8, 0, 16, 11, 7), Block.box(0, 11, 5, 16, 16, 16))),
		UPPER_SOLID = Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 13, 16, 14, 16), Block.box(0, 8, 0, 16, 11, 7), Block.box(0, 11, 5, 16, 16, 16)));

	public StallBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(COLOR, DyeColor.RED));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(StallBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, HALF, COLOR); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new StallEntity(pos, state) : null; }
	@Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER).get(state.getValue(FACING)); }
	@Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER_SOLID).get(state.getValue(FACING)); }
	@Override protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }
	@Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

	private static BlockPos counter(BlockState state, BlockPos pos) { return state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below(); }
	/** The stall this block belongs to, or null. */
	public static StallEntity at(BlockGetter level, BlockPos pos, BlockState state) { return state.getBlock() instanceof StallBlock && level.getBlockEntity(counter(state, pos)) instanceof StallEntity be ? be : null; }

	// ---- standing and falling together ----

	@Override public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		Level level = context.getLevel();
		return pos.getY() < level.getMaxY() && level.getBlockState(pos.above()).canBeReplaced(context) ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()) : null;
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
		if (!level.isClientSide() && placer instanceof Player p && level.getBlockEntity(pos) instanceof StallEntity be) be.setOwner(p.getUUID(), p.getGameProfile().name());
	}

	@Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		boolean lower = state.getValue(HALF) == DoubleBlockHalf.LOWER;
		if (direction != (lower ? Direction.UP : Direction.DOWN)) return state;
		if (!neighbor.is(this) || neighbor.getValue(HALF) == state.getValue(HALF)) return Blocks.AIR.defaultBlockState();
		return state.setValue(COLOR, neighbor.getValue(COLOR)).setValue(FACING, neighbor.getValue(FACING));
	}

	@Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		// In creative breaking the awning must not drop the counter as an item.
		if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(HALF) == DoubleBlockHalf.UPPER && level.getBlockState(pos.below()).is(this)) level.destroyBlock(pos.below(), false, player);
		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Only the owner can break it. A stall without an owner is anybody's. */
	static boolean mayBreak(Player player, BlockGetter level, BlockPos pos, BlockState state) {
		StallEntity be = at(level, pos, state);
		return be == null || be.owner() == null || be.mine(player);
	}
	@Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) { return mayBreak(player, level, pos, state) ? super.getDestroyProgress(state, player, level, pos) : 0; }

	// ---- using ----

	@Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		StallEntity be = at(level, pos, state);
		if (!(stack.getItem() instanceof DyeItem dye) || be == null || !be.mine(player) || state.getValue(COLOR) == dye.getDyeColor()) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		// The other half takes the colour over by itself, see updateShape.
		BlockPos counter = counter(state, pos);
		level.setBlock(counter, level.getBlockState(counter).setValue(COLOR, dye.getDyeColor()), Block.UPDATE_ALL);
		level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
		stack.consume(1, player);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		StallEntity be = at(level, pos, state);
		if (be == null) return InteractionResult.PASS;
		if (level.isClientSide()) { if (!be.mine(player) && be.owner() != null) open.accept(be.getBlockPos()); return InteractionResult.SUCCESS; }
		if (player instanceof ServerPlayer p && !Away.is(p)) {
			// Placed by a command or a machine: whoever comes first may have it.
			if (be.owner() == null && Stalls.real(level)) be.setOwner(p.getUUID(), p.getGameProfile().name());
			if (be.mine(p)) Stalls.openStock(p, be);
		}
		return InteractionResult.SUCCESS_SERVER;
	}
}
