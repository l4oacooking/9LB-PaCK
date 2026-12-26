package dev.season.api;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The server's side of phone apps. When a player opens an app, the server sends its state; when that changes, it sends it again to {@link #viewers}.
 * <pre>Apps.onOpen("bank", player -> Net.send(player, stateFor(player)));
 *for (ServerPlayer p : Apps.viewers(server, "bank")) Net.send(p, stateFor(p));</pre>
 */
public final class Apps {
	/** Sent by {@code AppScreen}: the player looks at this app now, or at none if the text is empty. */
	public record Looking(String app) implements CustomPacketPayload {
		public static final Type<Looking> TYPE = Net.type("looking");
		static final StreamCodec<RegistryFriendlyByteBuf, Looking> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Looking::app, Looking::new);
		@Override public Type<Looking> type() { return TYPE; }
	}

	private static final Map<String, Consumer<ServerPlayer>> OPENED = new HashMap<>();
	private static final Map<UUID, String> LOOKING = new HashMap<>();

	private Apps() {}

	public static void init() {
		Net.toServer(Looking.TYPE, Looking.CODEC, (m, player) -> {
			if (!OPENED.containsKey(m.app)) { LOOKING.remove(player.getUUID()); return; }
			LOOKING.put(player.getUUID(), m.app);
			OPENED.get(m.app).accept(player);
		});
		Players.onLeave((server, id) -> LOOKING.remove(id));
	}

	public static void onOpen(String app, Consumer<ServerPlayer> sendState) { OPENED.put(app, sendState); }
	public static List<ServerPlayer> viewers(MinecraftServer server, String app) {
		return server.getPlayerList().getPlayers().stream().filter(p -> app.equals(LOOKING.get(p.getUUID()))).toList();
	}
}
