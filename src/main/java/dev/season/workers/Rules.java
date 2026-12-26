package dev.season.workers;

import dev.season.Season;
import dev.season.api.Homes;
import java.util.UUID;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What workers touch and what they leave alone. */
public final class Rules {
	private Rules() {}

	/** Ores and other finds: they stay where they are. */
	public static boolean treasure(BlockState s) {
		return s.is(ConventionalBlockTags.ORES) || s.is(Blocks.ANCIENT_DEBRIS) || s.is(Blocks.BUDDING_AMETHYST) || s.is(Blocks.RAW_IRON_BLOCK) || s.is(Blocks.RAW_COPPER_BLOCK) || s.is(Blocks.RAW_GOLD_BLOCK) || s.is(Blocks.GILDED_BLACKSTONE);
	}

	static boolean liquid(BlockState s) { return s.getBlock() instanceof LiquidBlock || s.is(Blocks.BUBBLE_COLUMN); }

	/** Whether they dig this block, not asking whose land it is. Never bedrock, never anything with contents, never a block of this mod: a stage or a home sign has a meaning to somebody. */
	public static boolean digs(ServerLevel level, BlockPos pos, BlockState s) {
		return !s.isAir() && !liquid(s) && !treasure(s) && !s.hasBlockEntity() && s.getDestroySpeed(level, pos) >= 0 && !s.is(BlockTags.FIRE) && !s.is(BlockTags.PORTALS)
			&& !BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Season.ID);
	}

	/** Somebody else's territory. The height does not matter. */
	public static boolean foreign(ServerLevel level, BlockPos pos, UUID customer) { return Homes.ownerAt(level, pos).filter(o -> !o.equals(customer)).isPresent(); }

	/** The tool for a block, as it lies in their hand. */
	static ItemStack tool(BlockState s) {
		return new ItemStack(s.is(BlockTags.NEEDS_DIAMOND_TOOL) ? Items.DIAMOND_PICKAXE : s.is(BlockTags.MINEABLE_WITH_PICKAXE) ? Items.IRON_PICKAXE : s.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Items.IRON_SHOVEL
			: s.is(BlockTags.LEAVES) || s.is(BlockTags.WOOL) ? Items.SHEARS : s.is(BlockTags.MINEABLE_WITH_HOE) ? Items.IRON_HOE : Items.IRON_AXE);
	}

	/** Chests and barrels of the game itself. Containers of other parts belong to their own rules. */
	static boolean chest(BlockState s) {
		return (s.getBlock() instanceof ChestBlock || s.getBlock() instanceof BarrelBlock || s.getBlock() instanceof ShulkerBoxBlock) && !(s.getBlock() instanceof EnderChestBlock)
			&& BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Identifier.DEFAULT_NAMESPACE);
	}

	/** What is in the chest there, both halves of a double one, or null if there is none any more. */
	static Container open(ServerLevel level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (!chest(s)) return null;
		if (s.getBlock() instanceof ChestBlock c) return ChestBlock.getContainer(c, s, level, pos, true);
		return level.getBlockEntity(pos) instanceof Container c ? c : null;
	}

	public static Item item(Goods g) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(g.id())); }
}
