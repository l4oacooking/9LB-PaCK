package dev.season.api;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Whose home is where. A player marks theirs with the home sign (part {@code missions}); the area around it is their territory. One home per player. */
public final class Homes {
	/** Blocks to each side; height does not matter. */
	public static final int RADIUS = 24;
	private static final Store<Map<UUID, GlobalPos>> HOMES = new Store<>("homes", Codec.unboundedMap(UUIDUtil.STRING_CODEC, GlobalPos.CODEC), Map::of);

	private static Consumer<ServerPlayer> wake = p -> {};

	private Homes() {}

	/** Filled by the part that has the town stone. */
	public static void onWakeUp(Consumer<ServerPlayer> how) { wake = how; }
	/** Brings somebody without a bed of their own to the town stone, if there is one. For a player who was sent to the world's spawn without a real death. */
	public static void wakeUp(ServerPlayer player) { wake.accept(player); }

	public static Map<UUID, GlobalPos> all(MinecraftServer server) { return HOMES.get(server); }
	public static Optional<GlobalPos> of(MinecraftServer server, UUID player) { return Optional.ofNullable(HOMES.get(server).get(player)); }

	/** @param at null = no home any more */
	public static void set(MinecraftServer server, UUID player, GlobalPos at) {
		Map<UUID, GlobalPos> all = new HashMap<>(HOMES.get(server));
		if (at == null) all.remove(player); else all.put(player, at);
		HOMES.set(server, all);
	}

	/** Whose territory this is. Where two overlap, the nearer home sign counts. */
	public static Optional<UUID> ownerAt(ServerLevel level, BlockPos pos) {
		UUID best = null;
		long bestFar = Long.MAX_VALUE;
		for (Map.Entry<UUID, GlobalPos> e : HOMES.get(level.getServer()).entrySet()) {
			if (e.getValue().dimension() != level.dimension()) continue;
			long dx = e.getValue().pos().getX() - pos.getX(), dz = e.getValue().pos().getZ() - pos.getZ(), far = dx * dx + dz * dz;
			if (Math.abs(dx) <= RADIUS && Math.abs(dz) <= RADIUS && far < bestFar) { best = e.getKey(); bestFar = far; }
		}
		return Optional.ofNullable(best);
	}
}
