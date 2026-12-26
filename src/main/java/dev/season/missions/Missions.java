package dev.season.missions;

import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Homes;
import dev.season.api.Players;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Secret missions, homes and the town. */
public final class Missions implements ModInitializer {
	private static final float SAFE = 3_600_000;
	/** Solid for the game, although it is thin: water would wash it away otherwise, and with it somebody's home. */
	public static final HomeSignBlock HOME_SIGN = Season.block("home_sign", HomeSignBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f, SAFE).sound(SoundType.WOOD).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK));
	public static final TownStoneBlock TOWN_STONE = Season.block("town_stone", TownStoneBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3, SAFE).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final RubberDuckBlock DUCK = Season.block("rubber_duck", RubberDuckBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).instabreak().sound(SoundType.SLIME_BLOCK).noOcclusion().pushReaction(PushReaction.DESTROY));
	public static final BlockEntityType<PlateBlockEntity> PLATE = Season.blockEntity("missions_plate", PlateBlockEntity::new, HOME_SIGN, TOWN_STONE);

	/** Set by the client: opens the menu of a home sign or a town stone. */
	public static Consumer<PlateBlockEntity> openPlate = plate -> {};

	private static boolean gone;

	/** Called when a snowball has hit a player. */
	public static void snowball(ServerPlayer victim, Entity thrower, ItemStack ball) { Agency.hit(victim, thrower, ball); }

	@Override public void onInitialize() {
		MissionsNet.init();
		Apps.onOpen(Agency.APP, Agency::show);
		Apps.onOpen(Places.APP, Places::show);
		Players.onFirstJoin(Places::wakeUp);
		Homes.onWakeUp(Places::wakeUp);
		Players.onJoin(p -> { Agency.show(p); Places.tell(p.level().getServer()); });
		// Whoever leaves is still in the list of players at this moment, so the map is sent a little later.
		Players.onLeave((server, id) -> gone = true);
		ServerPlayerEvents.AFTER_RESPAWN.register((old, now, alive) -> Places.wakeUp(now));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Places.tick(server);
			Agency.tick(server);
			if (gone) { gone = false; Places.tell(server); }
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Agency.forget(); Places.forget(); });
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> { if (be instanceof PlateBlockEntity plate) Places.loaded(plate); });
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer p && !p.isSpectator() && !Away.is(p)) {
				Run r = Agency.of(p.level().getServer(), p.getUUID());
				BlockPos pos = hit.getBlockPos();
				if (r != null && r.planted == null) Checks.touch(r, p.level(), pos, pos.relative(hit.getDirection()));
			}
			return InteractionResult.PASS;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (entity instanceof ServerPlayer victim && player instanceof ServerPlayer) Agency.hit(victim, player, player.getItemInHand(hand));
			return InteractionResult.PASS;
		});
	}
}
