package dev.season.client;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The players' side of {@code dev.season.api.Net}. */
public final class ClientNet {
	private ClientNet() {}

	/** What to do with a message from the server. Runs on the game's own thread. */
	public static <T extends CustomPacketPayload> void on(CustomPacketPayload.Type<T> type, Consumer<T> what) {
		ClientPlayNetworking.registerGlobalReceiver(type, (message, context) -> what.accept(message));
	}

	public static void send(CustomPacketPayload message) { if (ClientPlayNetworking.canSend(message.type())) ClientPlayNetworking.send(message); }
}
