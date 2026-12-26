package dev.season.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;

/**
 * Players who are not in the real world right now, because they are in a tournament. Whatever they carry is only a copy, so nothing may be sold, stored, paid with or rewarded:
 * every action with items or money asks here first.
 */
public final class Away {
	private static final List<Predicate<ServerPlayer>> WHO = new ArrayList<>();
	private Away() {}
	public static void when(Predicate<ServerPlayer> who) { WHO.add(who); }
	public static boolean is(ServerPlayer player) { for (Predicate<ServerPlayer> w : WHO) if (w.test(player)) return true; return false; }
}
