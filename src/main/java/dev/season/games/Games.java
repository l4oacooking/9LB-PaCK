package dev.season.games;

import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Six tournaments for the arena: manhunt, bingo, item race, hide and seek, monster waves and falling floor. */
public final class Games implements ModInitializer {
	/** The tiles of the falling floor. They only exist in that game, so there is no item for them. */
	public static final FloorBlock FLOOR = Season.blockOnly("games_floor", FloorBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(-1, 3600000).noLootTable()
		.sound(SoundType.DEEPSLATE_TILES).lightLevel(s -> 11).isValidSpawn((s, l, p, e) -> false));
	public static final RaceListItem LIST = Season.hiddenItem("games_list", RaceListItem::new, new Item.Properties().stacksTo(1)), CARD = Season.hiddenItem("games_bingo_card", RaceListItem::new, new Item.Properties().stacksTo(1));

	/** Pictures for the phone. */
	static final Item MANHUNT = badge("games_manhunt"), BINGO = badge("games_bingo"), RACE = badge("games_race"), HIDE = badge("games_hide"), WAVES = badge("games_waves"), FLOORS = badge("games_floors");

	private static Item badge(String name) { return Season.hiddenItem(name, Item::new, new Item.Properties().stacksTo(1)); }

	@Override public void onInitialize() {
		GamesNet.init();
		dev.season.arena.Games.add(new Manhunt());
		dev.season.arena.Games.add(new Bingo());
		dev.season.arena.Games.add(new ItemRace());
		dev.season.arena.Games.add(new HideAndSeek());
		dev.season.arena.Games.add(new MonsterWaves());
		dev.season.arena.Games.add(new FallingFloor());
		ServerTickEvents.END_SERVER_TICK.register(Play::watch);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer by && entity instanceof ServerPlayer who) HideAndSeek.hit(by, who);
			return InteractionResult.PASS;
		});
	}
}
