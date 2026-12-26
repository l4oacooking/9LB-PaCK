package dev.season.races;

import dev.season.Season;
import dev.season.arena.Games;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Races on tracks that players build in the real world, and three tournaments for the arena: spleef, build battle and pig race. */
public final class Races implements ModInitializer {
	public static final String APP = "races";
	/** Explosions leave everything of a track alone. Whoever may take a plate away is asked in {@link Tracks#mayBreak}. */
	private static final float SAFE = 3_600_000;

	public static final PlateBlock START = plate("races_start", p -> new PlateBlock(PlateBlock.Kind.START, p), MapColor.COLOR_GREEN);
	public static final CheckpointBlock CHECKPOINT = plate("races_checkpoint", CheckpointBlock::new, MapColor.COLOR_BLUE);
	public static final PlateBlock FINISH = plate("races_finish", p -> new PlateBlock(PlateBlock.Kind.FINISH, p), MapColor.QUARTZ);
	public static final BoardBlock BOARD = Season.blockOnly("races_board", BoardBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f, SAFE).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final BlockEntityType<BoardEntity> BOARD_ENTITY = Season.blockEntity("races_board", BoardEntity::new, BOARD);

	/** Which track a book is for. */
	public static final DataComponentType<BookItem.Link> LINK = Season.component("races_book", BookItem.Link.CODEC, BookItem.Link.STREAM);

	static {
		for (Block b : List.of(START, CHECKPOINT, FINISH)) Season.item(b.builtInRegistryHolder().key().identifier().getPath(), q -> new PlateItem(b, q), about(new Item.Properties().useBlockDescriptionPrefix(), b.getDescriptionId(), 2));
		Season.item("races_board", q -> new BlockItem(BOARD, q), about(new Item.Properties().useBlockDescriptionPrefix(), BOARD.getDescriptionId(), 2));
	}

	public static final BookItem BOOK = Season.item("races_track_book", BookItem::new, about(new Item.Properties().stacksTo(1), "item.season.races_track_book", 3));
	/** Handed out while everybody votes in a build battle, and to say that one is done with building. */
	public static final List<VoteItem> VOTES = java.util.stream.IntStream.rangeClosed(1, 5).mapToObj(n -> Season.hiddenItem("races_vote_" + n, q -> new VoteItem(n, q), new Item.Properties().stacksTo(1))).toList();
	public static final VoteItem DONE = Season.hiddenItem("races_done", q -> new VoteItem(0, q), new Item.Properties().stacksTo(1));
	/** Pictures for the phone. */
	static final Item SPLEEF = badge("races_spleef"), BUILD = badge("races_build"), PIGS = badge("races_pigs");

	private static <T extends PlateBlock> T plate(String name, java.util.function.Function<BlockBehaviour.Properties, T> make, MapColor color) {
		return Season.blockOnly(name, make, BlockBehaviour.Properties.of().mapColor(color).strength(.8f, SAFE).sound(SoundType.COPPER).noOcclusion().noCollision().pushReaction(PushReaction.BLOCK));
	}
	private static Item badge(String name) { return Season.hiddenItem(name, Item::new, new Item.Properties().stacksTo(1)); }
	/** What to do with it, below its name. */
	private static Item.Properties about(Item.Properties p, String key, int lines) {
		return p.component(DataComponents.LORE, new ItemLore(java.util.stream.IntStream.rangeClosed(1, lines).<Component>mapToObj(n -> Component.translatable(key + ".about" + n).withStyle(s -> s.withItalic(false).withColor(0xb09b7c))).toList()));
	}

	@Override public void onInitialize() {
		RacesNet.init();
		Tracks.init();
		Heats.init();
		Games.add(new Spleef());
		Games.add(new BuildBattle());
		Games.add(new PigRace());
		// A round that is still remembered would hold on to a whole world.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Spleef.forget(); BuildBattle.forget(); PigRace.forget(); });
	}
}
