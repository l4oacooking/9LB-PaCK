package dev.season.races;

import com.mojang.serialization.Codec;
import dev.season.api.Money;
import dev.season.api.Store;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/** The fees of races that are still going on. They are saved with the world like all money, so after a crash everybody gets theirs back, and nothing is there twice. */
final class Purse {
	/** Race, player, dollars. */
	private static final Store<Map<UUID, Map<UUID, Long>>> HELD = new Store<>("races_held", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG)), Map::of);
	private static final String WHY = "Race did not count";

	private Purse() {}

	/** False, and nothing happens, if they do not have it. */
	static boolean take(MinecraftServer server, UUID race, UUID who, long fee, String why) {
		if (fee <= 0) return true;
		if (!Money.spend(server, who, fee, why)) return false;
		Map<UUID, Long> mine = new HashMap<>(HELD.get(server).getOrDefault(race, Map.of()));
		mine.merge(who, fee, Long::sum);
		set(server, race, mine);
		return true;
	}

	static Map<UUID, Long> of(MinecraftServer server, UUID race) { return HELD.get(server).getOrDefault(race, Map.of()); }

	/** One player gets theirs back. */
	static long back(MinecraftServer server, UUID race, UUID who) {
		Map<UUID, Long> mine = new HashMap<>(of(server, race));
		Long much = mine.remove(who);
		if (much == null) return 0;
		set(server, race, mine);
		Money.earn(server, who, much, Money.Source.REFUND, WHY);
		return much;
	}

	static void backAll(MinecraftServer server, UUID race) { for (UUID who : of(server, race).keySet()) back(server, race, who); }

	/** The race is decided: takes everything out, whoever calls this has to hand it out in the same moment. */
	static Map<UUID, Long> empty(MinecraftServer server, UUID race) {
		Map<UUID, Long> all = of(server, race);
		set(server, race, Map.of());
		return all;
	}

	/** After a crash, and before the server stops. */
	static void everything(MinecraftServer server) { for (UUID race : HELD.get(server).keySet()) backAll(server, race); }

	private static void set(MinecraftServer server, UUID race, Map<UUID, Long> mine) {
		if (mine.isEmpty() && !HELD.get(server).containsKey(race)) return;
		Map<UUID, Map<UUID, Long>> all = new HashMap<>(HELD.get(server));
		if (mine.isEmpty()) all.remove(race); else all.put(race, Map.copyOf(mine));
		HELD.set(server, Map.copyOf(all));
	}
}
