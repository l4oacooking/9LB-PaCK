package dev.season.api;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.level.ServerPlayer;

/** Who is fighting another player right now. Nobody may be carried out of a fight by an app or a menu. */
public final class Fights {
	/** In ticks. */
	public static final int LASTS = 200;
	private static final Map<UUID, Integer> LAST = new HashMap<>();

	private Fights() {}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (!(victim instanceof ServerPlayer hurt) || !(source.getEntity() instanceof ServerPlayer by) || hurt == by || Away.is(hurt)) return;
			int now = hurt.level().getServer().getTickCount();
			LAST.put(hurt.getUUID(), now);
			LAST.put(by.getUUID(), now);
		});
		// In singleplayer the next world starts in the same program, and counts from 0 again.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST.clear());
	}

	/** Whether they hurt another player, or were hurt by one, in the last 10 seconds. */
	public static boolean in(ServerPlayer player) {
		Integer last = LAST.get(player.getUUID());
		return last != null && player.level().getServer().getTickCount() - last < LASTS;
	}
}
