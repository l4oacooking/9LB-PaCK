package dev.season.api;

import com.mojang.serialization.Codec;
import java.time.LocalDate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/**
 * Time for prices, bounties, licences and everything else that waits. It only runs while somebody is playing, and sleeping does not skip it.
 * One game day is 20 minutes of play.
 */
public final class Clock {
	public static final long SECOND = 20, MINUTE = 60 * SECOND, DAY = 20 * MINUTE;
	private static final Store<Long> TIME = new Store<>("clock", Codec.LONG, () -> 0L);

	private Clock() {}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> { if (!server.getPlayerList().getPlayers().isEmpty()) TIME.set(server, TIME.get(server) + 1); });
	}

	/** Ticks played since the world began. */
	public static long now(MinecraftServer server) { return TIME.get(server); }

	/** The number of the real day, for things that happen once per real day. */
	public static long realDay() { return LocalDate.now().toEpochDay(); }

	/** "3 game days", "12 min", "40 s": how long a number of ticks is. */
	public static String text(long ticks) {
		if (ticks >= DAY) { long tenths = Math.round(ticks * 10.0 / DAY); return (tenths % 10 == 0 ? "" + tenths / 10 : tenths / 10 + "." + tenths % 10) + (tenths == 10 ? " game day" : " game days"); }
		if (ticks >= MINUTE) return Math.round((double) ticks / MINUTE) + " min";
		return Math.max(0, ticks / SECOND) + " s";
	}
}
