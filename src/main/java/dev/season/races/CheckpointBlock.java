package dev.season.races;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A checkpoint with its number on it. */
public class CheckpointBlock extends PlateBlock {
	/** 0 while it belongs to no track. */
	public static final IntegerProperty NUMBER = IntegerProperty.create("number", 0, Route.MOST);

	public CheckpointBlock(Properties p) {
		super(Kind.CHECKPOINT, p);
		registerDefaultState(defaultBlockState().setValue(NUMBER, 0));
	}

	@Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(CheckpointBlock::new); }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(NUMBER); }
}
