package dev.season.games;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A tile of the falling floor: marble on top, walnut in the middle, slate below, light and dark like a chessboard. It cracks when somebody steps on it; the round does that, not the block. */
public final class FloorBlock extends Block {
	public static final IntegerProperty FLOOR = IntegerProperty.create("floor", 0, Floors.COUNT - 1), CRACKS = IntegerProperty.create("cracks", 0, 2);
	public static final BooleanProperty DARK = BooleanProperty.create("dark");

	public FloorBlock(Properties p) {
		super(p);
		registerDefaultState(stateDefinition.any().setValue(FLOOR, 0).setValue(CRACKS, 0).setValue(DARK, false));
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FLOOR, CRACKS, DARK); }

	/** Landing on the next floor does not hurt: losing the tiles is bad enough. */
	@Override public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double distance) { entity.causeFallDamage(distance, 0, entity.damageSources().fall()); }
}
