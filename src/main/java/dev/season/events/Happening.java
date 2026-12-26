package dev.season.events;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** A surprise that runs for a while in the real world. What it must not forget is in a {@code Store}, so it goes on after a restart. */
public interface Happening {
	/** Called every tick until it has an answer: TRUE = it runs now, FALSE = there is no good place, null = still looking. */
	Boolean begin(MinecraftServer server);
	boolean running(MinecraftServer server);
	void tick(MinecraftServer server);
	/** Clears it away without a winner. */
	void stop(MinecraftServer server);
	/** The server has stopped: whatever is only in memory belongs to a world that is gone. */
	default void forget() {}
	/** What this player's phone and compass show. */
	Events.Now now(MinecraftServer server, ServerPlayer player);
}
