package dev.season.market;

import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Players;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Players' shops: stalls that sell also while their owner is away, and the licences for 14 groups of goods. */
public final class Market implements ModInitializer {
	/** Nothing but its owner takes it apart: no explosion, piston or water. The Wither and the dragon are kept off by tags. */
	public static final StallBlock STALL = Season.block("market_stall", StallBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f, 3_600_000).sound(SoundType.WOOD).noOcclusion().forceSolidOn()
		.pushReaction(PushReaction.BLOCK).lightLevel(s -> s.getValue(StallBlock.HALF) == DoubleBlockHalf.UPPER ? 9 : 0));
	public static final BlockEntityType<StallEntity> STALL_ENTITY = Season.blockEntity("market_stall", StallEntity::new, STALL);

	@Override public void onInitialize() {
		MarketNet.init();
		Apps.onOpen(MarketNet.APP, LicenceDesk::send);
		Money.onChange(LicenceDesk::balance);
		Players.onFirstJoin(p -> Notify.send(p, MarketNet.APP, "Your first licence is free", "Pick one in the Market app."));
		Players.onJoin(LicenceDesk::sendMine);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !(state.getBlock() instanceof StallBlock) || StallBlock.mayBreak(player, level, pos, state));
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> { if (be instanceof StallEntity stall) Stalls.loaded(stall); });
		ServerTickEvents.END_SERVER_TICK.register(server -> { Stalls.tick(server); LicenceDesk.tick(server); });
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> Stalls.tell(server, true));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> Stalls.forget());
	}
}
