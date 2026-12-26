package dev.season.contests;

import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Net;
import dev.season.api.Players;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Awards days and karaoke contests on the stages the players have built, and the large showcase screens. */
public final class Contests implements ModInitializer {
	public static final String APP = "contests";

	/** Opens the menus of the blocks; filled in by the client side. */
	public interface Client { void stage(BlockPos at); void screen(BlockPos at); }
	public static Client client = new Client() {
		@Override public void stage(BlockPos at) {}
		@Override public void screen(BlockPos at) {}
	};

	public static final StageBlock STAGE = Season.block("contests_stage", StageBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.2f).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY));
	public static final BlockEntityType<StageBlockEntity> STAGE_ENTITY = Season.blockEntity("contests_stage", StageBlockEntity::new, STAGE);
	public static final ScreenBlock SCREEN = Season.block("contests_screen", ScreenBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.2f).noOcclusion().sound(SoundType.WOOD)
		.lightLevel(s -> s.getValue(ScreenBlock.LIT) ? 7 : 0));
	public static final BlockEntityType<ScreenBlockEntity> SCREEN_ENTITY = Season.blockEntity("contests_screen", ScreenBlockEntity::new, SCREEN);

	public static final DataComponentType<Engraving> ENGRAVING = Season.component("contests_engraving", Engraving.CODEC, Engraving.STREAM);
	/** For an award, and for the best singer. */
	public static final TrophyBlock CUP = trophy("contests_cup"), MICROPHONE = trophy("contests_microphone");
	public static final BlockEntityType<TrophyBlockEntity> TROPHY_ENTITY = Season.blockEntity("contests_trophy", TrophyBlockEntity::new, CUP, MICROPHONE);

	private static TrophyBlock trophy(String name) {
		TrophyBlock block = Season.blockOnly(name, TrophyBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(.8f).noOcclusion().sound(SoundType.COPPER).pushReaction(PushReaction.DESTROY));
		Season.hiddenItem(name, p -> new TrophyItem(block, p), new Item.Properties().useBlockDescriptionPrefix().stacksTo(1).rarity(Rarity.RARE).fireResistant());
		return block;
	}

	static ItemStack trophy(Contest.Kind kind, Engraving engraving) {
		ItemStack s = new ItemStack(kind == Contest.Kind.KARAOKE ? MICROPHONE : CUP);
		s.set(ENGRAVING, engraving);
		return s;
	}

	@Override public void onInitialize() {
		Msg.init();
		Apps.onOpen(APP, p -> Net.send(p, Backstage.state(p)));
		Players.onJoin(p -> Backstage.changed(p.level().getServer()));
		// A host who leaves can be replaced, so the others must know.
		Players.onLeave((server, who) -> Backstage.soon());
		ServerTickEvents.END_SERVER_TICK.register(Backstage::tick);
		// Plates that a tour truck or a command has put there are stages as well.
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> Stages.arrived(be));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Stages.forget(); Backstage.forget(); });
	}
}
