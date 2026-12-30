package dev.season.test.games;

import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Takes the place of the arena: does what the contract says and nothing more, high above the test so that a big arena is in nobody's way. The test turns the time itself. */
final class StandInMatch implements Match {
	final GameTestHelper t;
	final List<ServerPlayer> alive = new ArrayList<>(), all = new ArrayList<>();
	/** Everybody who was made for this match, also those who are at home by now. */
	private final List<ServerPlayer> made = new ArrayList<>();
	final Map<UUID, List<String>> boards = new HashMap<>();
	final Map<UUID, Vec3> needles = new HashMap<>();
	/** The words each player has seen in the middle of the screen, the newest last. */
	final Map<UUID, List<String>> titles = new HashMap<>();
	/** Borders that only one player sees. */
	final Map<UUID, Integer> fences = new HashMap<>();
	/** Whom the others are after, as the lobby draws them. */
	private Set<UUID> drawn = Set.of();
	private int lasts;
	private final BlockPos center;
	private final Game game;
	private final boolean own;
	private final int radius, up;
	Round round;
	Set<UUID> winners;
	String nobody;
	int time;

	/** @param up blocks above the test: a different number for every test that builds something */
	StandInMatch(GameTestHelper t, Game game, int players, int up, boolean own) {
		this.t = t;
		this.game = game;
		this.own = own;
		this.up = up;
		radius = game.radius(players);
		lasts = game.minutes() * 1200;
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

	/** Builds everything, lets the players in and starts. */
	void start(int players) {
		round = game.start(this);
		int n = 0;
		while (!round.prepare()) if (n++ > 200) throw t.assertionException("prepare never ends");
		for (int i = 0; i < players; i++) alive.add(guest());
		drawn = Set.copyOf(game.draw(alive.stream().map(ServerPlayer::getUUID).toList(), Set.of()));
		for (ServerPlayer p : List.copyOf(alive)) round.enter(p);
		round.begin();
	}

	/** Somebody comes in who does not play. The arena does not tell the round. */
	@SuppressWarnings("removal") ServerPlayer guest() {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.getInventory().clearContent();
		made.add(p);
		all.add(p);
		place(p, Vec3.atBottomCenterOf(center.above(2)), 0);
		return p;
	}

	boolean over() { return winners != null || nobody != null; }
	void ticks(int n) { for (int i = 0; i < n && !over(); i++) { time++; round.tick(); } }
	/** Jumps to a moment. Only for games that ask for the time and not for what happened before. */
	void until(int then) { ticks(then - time); }
	/** Goes home. As in the arena, the round only hears of it if they were still in the game. */
	void leave(ServerPlayer p) { all.remove(p); if (alive.remove(p)) round.left(p); }
	/** Something went wrong: everybody is sent home, and the round hears nothing any more. */
	void breakOff() { alive.clear(); all.clear(); }

	void end() {
		for (ServerPlayer p : made) server().getPlayerList().remove(p);
		if (up > 0) {
			level().getEntitiesOfClass(Entity.class, new AABB(center).inflate(radius + 4, 40, radius + 4), e -> !(e instanceof Player)).forEach(Entity::discard);
			for (BlockPos b : BlockPos.betweenClosed(center.offset(-radius, -6, -radius), center.offset(radius, 34, radius))) {
				if (level().getBlockState(b).isAir()) continue;
				if (level().getBlockEntity(b) instanceof Container c) c.clearContent();
				level().setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
	}

	ServerPlayer other(ServerPlayer p) { return alive.stream().filter(o -> o != p).findFirst().orElseThrow(); }

	@Override public MinecraftServer server() { return t.getLevel().getServer(); }
	@Override public ServerLevel level() { return t.getLevel(); }
	@Override public BlockPos center() { return center; }
	@Override public int radius() { return radius; }
	@Override public int time() { return time; }
	@Override public int timeLeft() { return Math.max(0, lasts - time); }
	@Override public RandomSource random() { return level().getRandom(); }
	@Override public boolean ownItems() { return own; }
	@Override public Set<UUID> drawn() { return drawn; }
	@Override public void lasts(int ticks) { lasts = ticks; }
	@Override public Vec3 near(Vec3 at, int least, int most) { return at.add(least, 0, 0); }
	@Override public void fence(ServerPlayer p, Vec3 middle, int radius) { if (middle == null) fences.remove(p.getUUID()); else fences.put(p.getUUID(), radius); }
	@Override public List<ServerPlayer> alive() { return List.copyOf(alive); }
	@Override public List<ServerPlayer> everyone() { return List.copyOf(all); }
	@Override public void out(ServerPlayer p) { alive.remove(p); }
	@Override public void playOn(ServerPlayer p) {}
	@Override public void win(Collection<UUID> who) { if (over()) throw t.assertionException("the match ends twice"); winners = Set.copyOf(who); }
	@Override public void nobodyWins(String why) { if (over()) throw t.assertionException("the match ends twice"); nobody = why; }
	@Override public void place(ServerPlayer p, Vec3 at, float yaw) { p.snapTo(at.x, at.y, at.z, yaw, 0); }
	@Override public BlockPos ground(int x, int z) { return new BlockPos(x, center.getY(), z); }
	@Override public Vec3 spot(int n, int of, double share) { double a = n * 2 * Math.PI / Math.max(1, of); return Vec3.atBottomCenterOf(center.above()).add(Math.cos(a) * share * radius, 0, Math.sin(a) * share * radius); }
	@Override public void give(ServerPlayer p, ItemStack stack) { p.getInventory().add(stack.copy()); }
	@Override public void clearItems(ServerPlayer p) { p.getInventory().clearContent(); }
	@Override public void dropItems(ServerPlayer p) {}
	@Override public void border(double radius, int ticks) {}
	@Override public void title(ServerPlayer p, String title, String below) { for (ServerPlayer o : p == null ? everyone() : List.of(p)) titles.computeIfAbsent(o.getUUID(), k -> new ArrayList<>()).add((title + " " + below).strip()); }
	String title(ServerPlayer p) { return titles.getOrDefault(p.getUUID(), List.of("")).getLast(); }
	@Override public void board(List<String> lines) { check(lines); }
	@Override public void board(ServerPlayer p, List<String> lines) { check(lines); boards.put(p.getUUID(), List.copyOf(lines)); }
	@Override public void point(ServerPlayer p, Vec3 at, String label) { if (at == null) needles.remove(p.getUUID()); else needles.put(p.getUUID(), at); }
	private void check(List<String> lines) { if (lines.size() > 8) throw t.assertionException("too many lines: " + lines); }
}
