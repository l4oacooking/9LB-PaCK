package dev.season.museum;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An old chest to bury. The lid stands open while the owner fills it; once the map is drawn it is shut with a brass lock. */
public final class TreasureBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final BooleanProperty LOCKED = BlockStateProperties.LOCKED;
	/** The owner's menu at a buried chest. Set by the client. */
	public static Consumer<BlockPos> open = pos -> {};
	private static final Map<Direction, VoxelShape> SHUT = Shapes.rotateHorizontal(Block.box(1, 0, 2, 15, 13, 14)), WIDE = Shapes.rotateHorizontal(Shapes.or(Block.box(1, 0, 2, 15, 9, 14), Block.box(1, 9, 11, 15, 16, 16)));

	public TreasureBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LOCKED, false));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(TreasureBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LOCKED); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TreasureEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (s.getValue(LOCKED) ? SHUT : WIDE).get(s.getValue(FACING)); }
	@Override protected boolean isPathfindable(BlockState s, PathComputationType type) { return false; }
	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
	@Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		if (!level.isClientSide() && placer instanceof Player p && level.getBlockEntity(pos) instanceof TreasureEntity be) be.setOwner(p.getUUID(), p.getGameProfile().name());
	}

	/** Only its owner can break it. */
	@Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof TreasureEntity be && be.owner() != null && !be.mine(player) ? 0 : super.getDestroyProgress(state, player, level, pos);
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level.getBlockEntity(pos) instanceof TreasureEntity be)) return InteractionResult.PASS;
		if (level.isClientSide()) { if (be.hunt() > 0 && be.mine(player)) open.accept(pos); return InteractionResult.SUCCESS; }
		if (player instanceof ServerPlayer p) Hunts.use(p, be);
		return InteractionResult.SUCCESS_SERVER;
	}
}
