package dev.season.api;

import dev.season.Season;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Messages between the players' games and the server. Call these from the part's main entrypoint.
 * The client side is {@code ClientNet}. A handler on the server must check everything it is told: distance, numbers, lengths, money, permission.
 */
public final class Net {
	private static final Map<UUID, Budget> BUDGETS = new HashMap<>();

	private Net() {}

	public static void init() { Players.onLeave((server, id) -> BUDGETS.remove(id)); }

	public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) { return new CustomPacketPayload.Type<>(Season.id(name)); }

	/** A message a player's game may send. The handler runs on the server thread. */
	public static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) { toServer(type, codec, 1, handler); }

	/**
	 * @param cost how much work it makes for the server or the other players. Everybody has 60 to spend at once and gets 20 more per second, and what is above that is not listened to:
	 * 1 for something normal, 10 for something that looks at thousands of blocks or sends much to everybody.
	 */
	public static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, int cost, BiConsumer<T, ServerPlayer> handler) {
		PayloadTypeRegistry.playC2S().register(type, codec);
		ServerPlayNetworking.registerGlobalReceiver(type, (message, context) -> {
			ServerPlayer p = context.player();
			int tick = p.level().getServer().getTickCount();
			if (!p.hasDisconnected() && BUDGETS.computeIfAbsent(p.getUUID(), id -> new Budget(tick)).take(cost, tick)) handler.accept(message, p);
		});
	}

	/** A message the server sends. Register what happens with it in the client entrypoint: {@code ClientNet.on(TYPE, message -> ...)}. */
	public static <T extends CustomPacketPayload> void toClient(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		PayloadTypeRegistry.playS2C().register(type, codec);
	}

	public static void send(ServerPlayer player, CustomPacketPayload message) {
		if (ServerPlayNetworking.canSend(player, message.type())) ServerPlayNetworking.send(player, message);
	}

	/** Whether the player can reach this block and its chunk is there. Ask before every change to a block a message names. */
	public static boolean near(ServerPlayer player, BlockPos pos) {
		return player.isAlive() && player.level().isLoaded(pos) && player.isWithinBlockInteractionRange(pos, 4);
	}
}
