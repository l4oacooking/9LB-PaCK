package dev.season.arena;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Store;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/** Waits for the next big game that starts by itself, and says so: in the chat, which nothing else in this mod does, but the user asked for it, and with Minecraft's own bar at the top of the screen. */
final class Herald {
	private static final Codec<Surprise.Plan> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.optionalFieldOf("left", -1).forGetter(Surprise.Plan::left), Codec.STRING.optionalFieldOf("last", "").forGetter(Surprise.Plan::last),
		Codec.STRING.optionalFieldOf("next", "").forGetter(Surprise.Plan::next)).apply(i, Surprise.Plan::new));
	private static final Store<Surprise.Plan> PLAN = new Store<>("arena_next", CODEC, () -> Surprise.Plan.NEW);
	private static ServerBossEvent bar;

	private Herald() {}

	/** Every {@link Surprise#STEP} ticks. Returns the game that is to be announced now, or null. @param free there is no tournament and nobody is deciding about one */
	static Game next(MinecraftServer server, boolean free) {
		List<ServerPlayer> here = server.getPlayerList().getPlayers();
		List<String> games = Games.all().stream().filter(g -> g.cost() > 0 && g.minPlayers() <= here.size()).map(Game::id).toList();
		// Time with too few people does not count.
		if (games.isEmpty()) return null;
		Surprise.Plan plan = PLAN.get(server).after(Surprise.STEP, ThreadLocalRandom.current());
		if (!plan.equals(PLAN.get(server))) PLAN.set(server, plan);
		if (!plan.due() || !free || here.stream().anyMatch(Away::is)) return null;
		String next = plan.pick(games, ThreadLocalRandom.current());
		PLAN.set(server, plan.announced(next, ThreadLocalRandom.current()));
		return Games.get(next);
	}

	static void putOff(MinecraftServer server, Game game) { PLAN.set(server, PLAN.get(server).putOff(game.id())); }
	/** As if the waiting was over and it was this one's turn. */
	static void soon(MinecraftServer server, Game game) { PLAN.set(server, new Surprise.Plan(0, PLAN.get(server).last(), game.id())); }

	static void notSoon(MinecraftServer server) { PLAN.set(server, Surprise.Plan.NEW); }

	static void say(MinecraftServer server, String text) { server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(ChatFormatting.GOLD), false); }

	/** Every tick while one is announced. */
	static void show(MinecraftServer server, String title, int left) {
		if (bar == null) bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
		bar.setName(Component.literal(Surprise.bar(title, left)));
		bar.setProgress(Surprise.full(left));
		List<ServerPlayer> here = server.getPlayerList().getPlayers();
		for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!here.contains(p)) bar.removePlayer(p);
		// Does nothing for those who have it already.
		for (ServerPlayer p : here) bar.addPlayer(p);
	}
	static void hide() {
		if (bar == null) return;
		bar.removeAllPlayers();
		bar = null;
	}
	static ServerBossEvent bar() { return bar; }
}
