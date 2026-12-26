package dev.season.museum;

import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The museum the players fill together, and the treasure hunts they make for each other. */
public final class Museum implements ModInitializer {
	/** So hard for explosions that nothing on a stand or in the ground is ever blown up. */
	private static final float SAFE = 3_600_000;

	public static final DeskBlock DESK = Season.block("museum_desk", DeskBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f, SAFE).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 9).pushReaction(PushReaction.BLOCK));
	public static final StandBlock PEDESTAL = Season.block("museum_pedestal", p -> new StandBlock(StandBlock.Look.PEDESTAL, p), BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(2, SAFE).sound(SoundType.CALCITE).noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final StandBlock CASE = Season.block("museum_case", p -> new StandBlock(StandBlock.Look.CASE, p), BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f, SAFE).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final StandBlock FRAME = Season.block("museum_frame", p -> new StandBlock(StandBlock.Look.FRAME, p), BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(1, SAFE).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final TreasureBlock CHEST = Season.block("museum_treasure_chest", TreasureBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3, SAFE).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));

	public static final BlockEntityType<StandEntity> STAND = Season.blockEntity("museum_stand", StandEntity::new, PEDESTAL, CASE, FRAME);
	public static final BlockEntityType<TreasureEntity> TREASURE = Season.blockEntity("museum_treasure", TreasureEntity::new, CHEST);

	public static final DataComponentType<TreasureMapItem.Paper> MAP = Season.component("museum_map", TreasureMapItem.Paper.CODEC, TreasureMapItem.Paper.STREAM);
	public static final TreasureMapItem TREASURE_MAP = Season.hiddenItem("museum_treasure_map", TreasureMapItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	@Override public void onInitialize() {
		MuseumNet.init();
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> { if (be instanceof StandEntity stand) Halls.loaded(stand); });
		ServerTickEvents.END_SERVER_TICK.register(server -> { Halls.tick(server); Hunts.tick(server); });
	}
}
