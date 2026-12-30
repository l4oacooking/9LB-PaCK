package dev.season.test.races;

import dev.season.arena.Game;
import dev.season.arena.Games;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Takes the place of the arena, high above the test: it does what the contract says and nothing more. The test turns the time itself. */
final class StandInMatch implements Match {
	final GameTestHelper t;
	final List<ServerPlayer> alive = new ArrayList<>(), all = new ArrayList<>();
	List<String> board = List.of();
	Set<UUID> winners;
	String nobody;
	Round round;
	int time;
	private final Game game;
	private final BlockPos center;
	private final int radius;

	/** @param up blocks above the test, another height for every game */
	StandInMatch(GameTestHelper t, String game, int players, int up) {
		this.t = t;
		this.game = Games.get(game);
		radius = this.game.radius(players);
		center = t.absolutePos(new BlockPos(4, 0, 4)).above(up);
		chunks();
	}

	/** They stay until the server stops. The tests beside this one stand in the same chunks and still need them. */
	private void chunks() { for (int x = center.getX() - radius >> 4; x <= center.getX() + radius >> 4; x++) for (int z = center.getZ() - radius >> 4; z <= center.getZ() + radius >> 4; z++) { level().setChunkForced(x, z, true); level().getChunk(x, z); } }

	/** Whether everything that moves in the arena can be found. The land alone is there earlier. */
	boolean ready() {
		for (int x = center.getX() - radius >> 4; x <= center.getX() + radius >> 4; x++) for (int z = center.getZ() - radius >> 4; z <= center.getZ() + radius >> 4; z++) if (!level().areEntitiesActuallyLoadedAndTicking(new ChunkPos(x, z))) return false;
		return true;
	}

	@SuppressWarnings("removal") void start(int players) {
		for (int i = 0; i < players; i++) { ServerPlayer p = t.makeMockServerPlayerInLevel(); p.getInventory().clearContent(); all.add(p); alive.add(p); place(p, Vec3.atBottomCenterOf(center.above(2)), 0); }
		round = game.start(this);
		for (int n = 0; !round.prepare(); n++) if (n > 400) throw t.assertionException("prepare never ends");
		for (ServerPlayer p : all) round.enter(p);
		round.begin();
	}

	boolean over() { return winners != null || nobody != null; }
	void ticks(int n) { for (int i = 0; i < n && !over(); i++) { time++; round.tick(); } }

	void end() {
		for (ServerPlayer p : List.copyOf(all)) { p.stopRiding(); server().getPlayerList().remove(p); }
		level().getEntitiesOfClass(Entity.class, new AABB(center).inflate(radius + 4, 40, radius + 4), e -> !(e instanceof Player)).forEach(Entity::discard);
		for (BlockPos b : BlockPos.betweenClosed(center.offset(-radius, -18, -radius), center.offset(radius, 34, radius))) if (!level().getBlockState(b).isAir()) level().setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	@Override public MinecraftServer server() { return t.getLevel().getServer(); }
	@Override public ServerLevel level() { return t.getLevel(); }
	@Override public BlockPos center() { return center; }
	@Override public int radius() { return radius; }
	@Override public int time() { return time; }
	@Override public int timeLeft() { return Math.max(0, game.minutes() * 1200 - time); }
	@Override public RandomSource random() { return level().getRandom(); }
	@Override public boolean ownItems() { return false; }
	@Override public List<ServerPlayer> alive() { return List.copyOf(alive); }
	@Override public List<ServerPlayer> everyone() { return List.copyOf(all); }
	@Override public void out(ServerPlayer p) { alive.remove(p); }
	@Override public void playOn(ServerPlayer p) {}
	@Override public void win(Collection<UUID> who) { if (over()) throw t.assertionException("the match ends twice"); winners = Set.copyOf(who); }
	@Override public void nobodyWins(String why) { if (over()) throw t.assertionException("the match ends twice"); nobody = why; }
	@Override public void place(ServerPlayer p, Vec3 at, float yaw) { p.snapTo(at.x, at.y, at.z, yaw, 0); }
	@Override public BlockPos ground(int x, int z) { return new BlockPos(x, center.getY(), z); }
	@Override public Vec3 spot(int n, int of, double share) { return Vec3.atBottomCenterOf(center.above()); }
	@Override public void give(ServerPlayer p, ItemStack stack) { p.getInventory().add(stack.copy()); }
	@Override public void clearItems(ServerPlayer p) { p.getInventory().clearContent(); }
	@Override public void dropItems(ServerPlayer p) {}
	@Override public void border(double radius, int ticks) {}
	@Override public java.util.Set<java.util.UUID> drawn() { return java.util.Set.of(); }
	@Override public void lasts(int ticks) {}
	@Override public Vec3 near(Vec3 at, int least, int most) { return at; }
	@Override public void fence(ServerPlayer p, Vec3 middle, int radius) {}
	@Override public void title(ServerPlayer p, String title, String below) {}
	@Override public void board(List<String> lines) { check(lines); board = List.copyOf(lines); }
	@Override public void board(ServerPlayer p, List<String> lines) { check(lines); if (p == all.getFirst()) board = List.copyOf(lines); }
	@Override public void point(ServerPlayer p, Vec3 at, String label) {}
	private void check(List<String> lines) { if (lines.size() > 8) throw t.assertionException("too many lines: " + lines); }
}
