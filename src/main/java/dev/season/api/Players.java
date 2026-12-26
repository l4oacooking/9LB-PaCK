package dev.season.api;

import com.mojang.serialization.Codec;
import dev.season.Season;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Everybody who has ever played here, also while they are away. */
public final class Players {
	private static final Store<Map<UUID, String>> NAMES = new Store<>("players", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING), Map::of);
	private static final List<Consumer<ServerPlayer>> FIRST = new ArrayList<>(), JOIN = new ArrayList<>();

	private static final List<BiConsumer<MinecraftServer, UUID>> LEFT = new ArrayList<>();

	private Players() {}

	public static void init() {
		// Not the event of the connection: during that one the player is not in the server's list yet, and what is sent through the list would miss them.
		ServerPlayerEvents.JOIN.register(player -> {
			MinecraftServer server = player.level().getServer();
			String name = player.getGameProfile().name();
			Map<UUID, String> all = NAMES.get(server);
			boolean first = !all.containsKey(player.getUUID());
			if (!name.equals(all.get(player.getUUID()))) {
				Map<UUID, String> more = new HashMap<>(all);
				more.put(player.getUUID(), name);
				NAMES.set(server, Map.copyOf(more));
			}
			if (first) {
				Give.to(player, new ItemStack(Season.PHONE));
				FIRST.forEach(c -> c.accept(player));
			}
			JOIN.forEach(c -> c.accept(player));
		});
		// Fabric may call this from the network's thread when a connection breaks off. While the server stops, handing it over would run it right there, next to the thread that is saving everything anyway.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> { UUID id = handler.player.getUUID(); if (server.isSameThread() || !server.isStopped()) server.execute(() -> LEFT.forEach(c -> c.accept(server, id))); });
	}

	/** Runs once per player and world, before {@link #onJoin}. */
	public static void onFirstJoin(Consumer<ServerPlayer> what) { FIRST.add(what); }
	public static void onJoin(Consumer<ServerPlayer> what) { JOIN.add(what); }

	/** Somebody has left or lost the connection. Always on the server's thread. Not sure to come while the server stops: clear things in SERVER_STOPPED, too. */
	public static void onLeave(BiConsumer<MinecraftServer, UUID> what) { LEFT.add(what); }

	public static String name(MinecraftServer server, UUID player) { return NAMES.get(server).getOrDefault(player, "Somebody"); }
	/** Everybody who was ever here, with their names. */
	public static Map<UUID, String> all(MinecraftServer server) { return NAMES.get(server); }
	/** The player if online, else null. */
	public static ServerPlayer online(MinecraftServer server, UUID player) { return server.getPlayerList().getPlayer(player); }
}
