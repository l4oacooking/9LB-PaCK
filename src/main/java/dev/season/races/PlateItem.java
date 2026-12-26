package dev.season.races;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A plate in the hand. Pointed at water it goes on the water, for boat races. */
final class PlateItem extends BlockItem {
	/** Nobody can see the ground of deeper water anyway. */
	private static final int DEEPEST = 40;

	PlateItem(Block block, Properties p) { super(block, p); }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
		if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) return super.use(level, player, hand);
		return useOn(new UseOnContext(player, hand, hit));
	}

	/** Never on the ground below the water, where no boat would come over it. */
	@Override public BlockPlaceContext updatePlacementContext(BlockPlaceContext c) {
		BlockPos at = c.getClickedPos();
		for (int i = 0; i < DEEPEST && water(c.getLevel(), at) && water(c.getLevel(), at.above()); i++) at = at.above();
		return at.equals(c.getClickedPos()) || !c.getLevel().getBlockState(at).canBeReplaced() ? c : BlockPlaceContext.at(c, at, Direction.UP);
	}

	private static boolean water(Level level, BlockPos pos) { return level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource(); }
}
