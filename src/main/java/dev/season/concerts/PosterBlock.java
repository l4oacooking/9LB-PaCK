package dev.season.concerts;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A concert poster on a wall, two blocks high. It always shows the next concert, so it never has to be changed. */
public final class PosterBlock extends TallBlock {
	private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Block.box(0, 0, 14.5, 16, 16, 16));

	public PosterBlock(Properties p) { super(p); }

	@Override public BlockState getStateForPlacement(BlockPlaceContext c) {
		Direction side = c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection().getOpposite();
		BlockState s = placed(c.getLevel(), c.getClickedPos(), c, side);
		return s != null && wall(c.getLevel(), c.getClickedPos(), side) && wall(c.getLevel(), c.getClickedPos().above(), side) ? s : null;
	}
	private static boolean wall(LevelReader level, BlockPos pos, Direction facing) { BlockPos w = pos.relative(facing.getOpposite()); return level.getBlockState(w).isFaceSturdy(level, w, facing); }
	@Override protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) { return wall(level, pos, s.getValue(FACING)); }
	@Override protected void placedBy(Level level, BlockPos pos, Player player) { if (level.getBlockEntity(pos) instanceof PosterBlockEntity p) p.owner(player.getUUID()); }

	@Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) { return SHAPES.get(s.getValue(FACING)); }
	@Override protected BlockEntity make(BlockPos pos, BlockState s) { return new PosterBlockEntity(pos, s); }
	@Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) Concerts.client.poster(foot(pos, s));
		return InteractionResult.SUCCESS;
	}
}
