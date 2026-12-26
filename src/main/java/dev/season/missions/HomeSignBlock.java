package dev.season.missions;

import com.mojang.serialization.MapCodec;
import java.util.Map;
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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A nameplate: whoever puts it up lives there. On a wall, or on a post of its own. */
public class HomeSignBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty WALL = BooleanProperty.create("wall");
	private static final Map<Direction, VoxelShape> HANGING = Shapes.rotateHorizontal(Block.box(0, 2.5, 13.5, 16, 14, 16)), STANDING = Shapes.rotateHorizontal(Block.box(0, 0, 6, 16, 16, 10));

	public HomeSignBlock(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WALL, true));
	}

	@Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(HomeSignBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, WALL); }
	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PlateBlockEntity(pos, state); }
	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return (s.getValue(WALL) ? HANGING : STANDING).get(s.getValue(FACING)); }
	@Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
	@Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		if (c.getPlayer() instanceof ServerPlayer p && !Places.mayPutUp(p, c.getClickedPos(), true)) return null;
		Direction side = c.getClickedFace();
		return side.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING, side) : defaultBlockState().setValue(WALL, false).setValue(FACING, c.getHorizontalDirection().getOpposite());
	}

	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, state, by, stack);
		if (by instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof PlateBlockEntity b) Places.settle(p, b);
	}

	/** Only the owner can take down the sign of a home. One that no longer counts is only a piece of wood. */
	@Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PlateBlockEntity b && b.current() && b.owner() != null && !b.owner().equals(player.getUUID()) ? 0 : super.getDestroyProgress(state, player, level, pos);
	}

	@Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide() && level.getBlockEntity(pos) instanceof PlateBlockEntity b) Missions.openPlate.accept(b);
		return InteractionResult.SUCCESS;
	}
}
