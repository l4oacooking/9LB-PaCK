package dev.season.workers;

import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Players;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody on the way with a player. Who they are with and the last safe place is in {@link Guest} and saved; in here is only how they walk right now.
 * They go on foot. Whoever is left behind, stands before a wall or is in another world is gone as soon as nobody looks, and comes up from behind once the player is on firm ground: so boats, portals and long ways are no trouble.
 */
final class Follow {
	/** So near is with the player; from there on they run, a little faster than a player can; so far away they are left behind. */
	private static final double NEAR = 4, RUN = 9, LEFT = 32;
	/** So many looks for a place from where they can really walk to the player. Then any place around will do. */
	private static final int PICKY = 14;
	/** So many looks without a way to a player who is near, but upstairs or on a hill. Then they come up another way, too. */
	private static final int PATIENT = 25;

	private int noWay, behind, tries;

	/** The player they follow, or null while nobody can follow that player: not here, dead, or away in a tournament. */
	static ServerPlayer host(MinecraftServer server, Guest g) {
		ServerPlayer p = Players.online(server, g.host());
		return p == null || !p.isAlive() || p.isSpectator() || Away.is(p) ? null : p;
	}

	void tick(MinecraftServer server, Person p, Guest g) {
		ServerPlayer host = host(server, g);
		if (host == null) {
			// They wait where they are, see Crew.presence.
			noWay = behind = tries = 0;
			long now = Math.max(1, Clock.now(server));
			if (g.alone() == 0) Crew.save(server, p.with(g.alone(now))); else if (now - g.alone() > Guest.WAITS) Crew.giveUp(server, p);
			return;
		}
		if (g.alone() > 0) { Crew.save(server, p.with(g.alone(0))); return; }
		Worker b = Crew.body(p.id());
		if (b == null) { if (server.getTickCount() % 10 == 0) catchUp(host.level(), host, p); return; }
		b.idle = false;
		if (b.level() != host.level()) { fallBack(b); return; }
		if (server.getTickCount() % 40 == 0) remember(server, p, g, b);
		if (b.listens()) { b.halt(); return; }
		double far = b.distanceTo(host);
		if (far < NEAR) {
			noWay = behind = 0;
			b.halt();
			b.getLookControl().setLookAt(host, 30, 30);
			return;
		}
		if (server.getTickCount() % 10 == 0) {
			boolean way = b.getNavigation().moveTo(host, far > RUN ? 1.3 : 1.05);
			Path path = b.getNavigation().getPath();
			noWay = way && path != null && path.canReach() ? 0 : noWay + 1;
		}
		if (far > LEFT || noWay > (far > 12 ? 8 : PATIENT)) fallBack(b); else behind = 0;
	}

	/** Gone, but not before the eyes of anybody. Until then they keep walking. */
	private void fallBack(Worker b) {
		if (behind++ % 5 != 0 || behind < 400 && Spots.seen((ServerLevel) b.level(), b.position())) return;
		b.discard();
		noWay = behind = tries = 0;
	}

	/** They come up from behind. Not onto water and not into the air, so somebody in a boat or on wings is on their own until they are on land again. */
	private void catchUp(ServerLevel level, ServerPlayer host, Person p) {
		if (!level.isPositionEntityTicking(host.blockPosition())) return;
		Vec3 from = Spots.unseen(level, host.position(), 6, tries < PICKY ? 16 : 28, level.random);
		if (tries++ > 1000) tries = PICKY;
		if (from == null) return;
		Worker b = Crew.make(level, p, from);
		b.setOnGround(true);
		Path way = b.getNavigation().createPath(host, 2);
		if (tries <= PICKY && (way == null || !way.canReach())) { b.discard(); return; }
		tries = 0;
		Crew.enter(level, p, b);
	}

	/** Every few blocks the last safe place is written down, for the case that the player or the server is suddenly gone. */
	private static void remember(MinecraftServer server, Person p, Guest g, Worker b) {
		ServerLevel level = (ServerLevel) b.level();
		BlockPos at = b.blockPosition();
		if (g.last().dimension() == level.dimension() && g.last().pos().closerThan(at, 8) || !b.onGround() || !Spots.standable(level, at) || level.getBlockState(at.below()).is(Blocks.FARMLAND)) return;
		Crew.save(server, p.with(g.last(GlobalPos.of(level.dimension(), at))));
	}
}
