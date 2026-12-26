package dev.season.concerts;

import com.mojang.serialization.Codec;
import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;

/** Concert tours with tickets, posters and ticket gates, and the truck that brings the stage along. */
public class Concerts implements ModInitializer {
	/** What only a player's own game can do: open menus. Filled in by the client. */
	public interface Client {
		void poster(BlockPos at);
		void gate(BlockPos at);
		void ticket(ItemStack ticket);
		/** @param hit null = into the air */
		void truck(ItemStack truck, BlockHitResult hit);
	}
	public static Client client;

	public static final DataComponentType<TicketItem.Info> TICKET_INFO = Season.component("concert_ticket", TicketItem.Info.CODEC, TicketItem.Info.STREAM);
	/** See {@link TicketItem#USED}. */
	public static final DataComponentType<Integer> TORN = Season.component("concert_ticket_torn", Codec.INT, ByteBufCodecs.VAR_INT);
	public static final DataComponentType<TruckItem.Cargo> CARGO = Season.component("tour_truck_cargo", TruckItem.Cargo.CODEC, TruckItem.Cargo.STREAM);

	public static final PosterBlock POSTER = Season.block("concert_poster", PosterBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(.4f).sound(SoundType.SCAFFOLDING).noCollision().noOcclusion()
		.ignitedByLava().pushReaction(PushReaction.DESTROY));
	/** Only its owner can break it, so nothing else may either. */
	public static final GateBlock GATE = Season.block("ticket_gate", GateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(2, 3_600_000).sound(SoundType.COPPER).noOcclusion().dynamicShape().forceSolidOn()
		.pushReaction(PushReaction.BLOCK));
	public static final TicketItem TICKET = Season.hiddenItem("concert_ticket", TicketItem::new, new Item.Properties().stacksTo(1));
	public static final TruckItem TRUCK = Season.item("tour_truck", TruckItem::new, new Item.Properties().stacksTo(1).fireResistant());

	public static final BlockEntityType<PosterBlockEntity> POSTER_ENTITY = Season.blockEntity("concert_poster", PosterBlockEntity::new, POSTER);
	public static final BlockEntityType<GateBlockEntity> GATE_ENTITY = Season.blockEntity("ticket_gate", GateBlockEntity::new, GATE);

	@Override public void onInitialize() {
		Msg.init();
		Placers.init();
		Depot.init();
		Gates.init();
		Till.init();
		Tours.init();
		// Before a chest opens or a button is pressed: with the truck in the hand every block is just a corner.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).is(TRUCK) || player.isSpectator()) return InteractionResult.PASS;
			if (level.isClientSide()) client.truck(player.getItemInHand(hand), hit);
			return InteractionResult.SUCCESS;
		});
	}
}
