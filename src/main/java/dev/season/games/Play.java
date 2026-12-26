package dev.season.games;

import dev.season.api.Players;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What the rounds of all five games share. */
abstract class Play implements Round {
	/** The app of the arena, for notifications. */
	static final String APP = "tournaments";
	/** Rounds that have begun and have not ended. */
	private static final Set<Play> RUNNING = new HashSet<>();

	final Match match;
	/** Everybody who may have something of this game on their screen or on them, also those who only watch. */
	private final Set<UUID> inside = new HashSet<>();
	private boolean over;

	Play(Match match) { this.match = match; }

	final boolean over() { return over; }

	/** Call it first in begin: from now on something may stay on the players' screens. */
	final void opened() {
		everyone(p -> inside.add(p.getUUID()));
		RUNNING.add(this);
	}

	/** The game's own tick. */
	abstract void step();
	@Override public final void tick() { if (!over) step(); }

	/** Ends the match, once. What was sent to the screens is taken back first. */
	final void finish(Collection<UUID> winners, String ifNobody) {
		if (over) return;
		over = true;
		RUNNING.remove(this);
		List<UUID> won = List.copyOf(winners);
		tidy();
		List.copyOf(inside).forEach(this::takeBack);
		if (won.isEmpty()) match.nobodyWins(ifNobody); else match.win(won);
	}

	/** Takes away what only this game has put into the arena. */
	void tidy() {}
	/** Somebody has come to watch while it runs. */
	void came(ServerPlayer p) {}
	/** Takes back what only this game shows to a player or has put on them. They may be at home already, with their own things and effects. */
	void clean(ServerPlayer p) {}
	/** Somebody who played went home before the end. */
	void gone(ServerPlayer p) {}

	private void takeBack(UUID id) {
		if (!inside.remove(id)) return;
		ServerPlayer p = Players.online(match.server(), id);
		if (p != null) clean(p);
	}

	@Override public final void left(ServerPlayer p) {
		takeBack(p.getUUID());
		if (!over) gone(p);
	}

	/**
	 * The arena says when a player leaves, but not when somebody goes who is out or only watched, and not when it breaks a match off.
	 * Nobody shall see nameless friends or a blindfold at home because of that.
	 */
	static void watch(MinecraftServer server) {
		if (RUNNING.isEmpty() || server.getTickCount() % 10 != 0) return;
		for (Play r : List.copyOf(RUNNING)) {
			if (r.match.server() != server) { RUNNING.remove(r); continue; }
			Set<UUID> here = r.match.everyone().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
			for (UUID id : List.copyOf(r.inside)) if (!here.contains(id)) r.takeBack(id);
			r.everyone(p -> { if (r.inside.add(p.getUUID())) r.came(p); });
			if (r.inside.isEmpty()) { r.over = true; RUNNING.remove(r); }
		}
	}

	static List<Play> running() { return List.copyOf(RUNNING); }

	final List<UUID> ids() { return match.alive().stream().map(ServerPlayer::getUUID).toList(); }
	final void everyone(Consumer<ServerPlayer> what) { List.copyOf(match.everyone()).forEach(what); }

	/** Somebody went home while the countdown was running and too few are left. The arena normally notices first. */
	final boolean tooFew(int need) {
		if (match.alive().size() >= need) return false;
		finish(List.of(), "Too few players are left.");
		return true;
	}

	@Override public boolean use(ServerPlayer player, BlockPos pos) { return Cues.forbidden(match, pos); }
}
