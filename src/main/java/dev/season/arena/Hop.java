package dev.season.arena;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;

/**
 * The step from the real world into its copy and back. Nobody notices it: the player's game keeps the land it has, and is only sent the pieces that look different at the other side.
 * Only the creatures are taken away and sent again, all within one tick.
 */
public final class Hop {
	private static ServerPlayer who;
	/** Land that somebody's game still has from the other side, and when the server wanted to send it to them for the first time. */
	private static final Map<UUID, Long2IntMap> KNOWN = new HashMap<>();
	private static final int NEVER = Integer.MIN_VALUE;
	/** Minecraft often wants to send a piece twice, once because somebody is near and once because it is ready. So many ticks apart it is still the same one. */
	private static final int TWICE = 100;

	private Hop() {}

	private static boolean between(Level a, Level b) { return Mirror.is(a) && b.dimension() == Level.OVERWORLD || a.dimension() == Level.OVERWORLD && Mirror.is(b); }

	public static void begins(ServerPlayer p, TeleportTransition to) {
		ServerLevel from = p.level(), level = to.newLevel();
		if (from == level) return;
		KNOWN.remove(p.getUUID());
		if (p.isRemoved() || !between(from, level)) return;
		who = p;
		Long2IntMap known = new Long2IntOpenHashMap();
		ChunkTrackingView there = ChunkTrackingView.of(new ChunkPos(Mth.floor(to.position().x) >> 4, Mth.floor(to.position().z) >> 4), Mth.clamp(p.requestedViewDistance(), 2, level.getServer().getPlayerList().getViewDistance()));
		p.getChunkTrackingView().forEach(c -> {
			if (p.connection.chunkSender.isPending(c.toLong())) return;
			if (!there.contains(c)) { p.connection.send(new ClientboundForgetLevelChunkPacket(c)); return; }
			if (Mirror.same(c.toLong()) || !Mirror.is(from) && Mirror.unseen(c.toLong())) known.put(c.toLong(), NEVER);
		});
		KNOWN.put(p.getUUID(), known);
	}
	/** Whether the game of this player must not be told that it is in another world. */
	public static boolean quiet(ServerPlayer p) { return who == p; }
	public static void ends(ServerPlayer p) { if (who == p) who = null; }

	/** The server is about to send this piece. True if they have it already, exactly as it is. */
	public static boolean knows(ServerPlayer p, ChunkPos pos) {
		Long2IntMap known = KNOWN.get(p.getUUID());
		long at = pos.toLong();
		if (known == null || !known.containsKey(at)) return false;
		int now = p.level().getServer().getTickCount(), first = known.get(at);
		if (first == NEVER) known.put(at, first = now);
		if (now - first <= TWICE && (Mirror.same(at) || !Mirror.busy())) return true;
		known.remove(at);
		return false;
	}
	public static void forgets(ServerPlayer p, ChunkPos pos) {
		if (KNOWN.isEmpty()) return;
		Long2IntMap known = KNOWN.get(p.getUUID());
		if (known != null && who != p) known.remove(pos.toLong());
	}
	static void left(UUID player) { KNOWN.remove(player); }
	static void clear() { KNOWN.clear(); who = null; }
}
