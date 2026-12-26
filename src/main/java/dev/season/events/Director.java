package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** Decides when something happens, and keeps it going. One surprise at a time. */
public final class Director {
	/** @param next when the next one is due @param ended when the last one was over @param night the last night that was asked about the moon */
	record Plan(long next, long ended, String last, long night) {
		static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("next").forGetter(Plan::next), Codec.LONG.optionalFieldOf("ended", 0L).forGetter(Plan::ended),
			Codec.STRING.optionalFieldOf("last", "").forGetter(Plan::last), Codec.LONG.optionalFieldOf("night", -1L).forGetter(Plan::night)).apply(i, Plan::new));
	}

	static final Random RANDOM = new Random();
	public static final Map<String, Happening> KINDS = new LinkedHashMap<>();
	static { KINDS.put("crash", new Crash()); KINDS.put("cart", new Cart()); KINDS.put("fishing", new Fishing()); KINDS.put("moon", new Moon()); }
	private static final Store<Plan> PLAN = new Store<>("events_plan", Plan.CODEC, () -> new Plan(-1, 0, "", -1));
	/** Being prepared, like looking for a place. After a restart it simply starts again. */
	private static String preparing = "";

	private Director() {}

	static void forget() { preparing = ""; KINDS.values().forEach(Happening::forget); }

	/** What runs right now, or "". */
	public static String running(MinecraftServer server) { for (Map.Entry<String, Happening> e : KINDS.entrySet()) if (e.getValue().running(server)) return e.getKey(); return ""; }

	/** A name for the one that runs right now, different from the one of the same kind last week. "" if there is none. */
	static String which(MinecraftServer server) { String runs = running(server); return runs.isEmpty() ? "" : runs + PLAN.get(server).ended; }

	/** Players who are really here: not in a tournament and not watching. */
	static List<ServerPlayer> playing(MinecraftServer server) { return server.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator() && !Away.is(p)).toList(); }
	static List<ServerPlayer> outside(MinecraftServer server) { return playing(server).stream().filter(p -> p.level().dimension() == Level.OVERWORLD).toList(); }

	static void tick(MinecraftServer server) {
		if (server.getPlayerList().getPlayers().isEmpty()) return;
		long now = Clock.now(server);
		Plan plan = PLAN.get(server);
		if (plan.next < 0) { PLAN.set(server, plan = new Plan(now + Schedule.gap(RANDOM.nextDouble()), now, "", -1)); }
		String runs = running(server);
		if (!runs.isEmpty()) {
			Happening h = KINDS.get(runs);
			h.tick(server);
			if (!h.running(server)) over(server, runs);
			else if (now % 40 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) Events.sendNow(p);
			return;
		}
		if (!preparing.isEmpty()) {
			String kind = preparing;
			Boolean ready = KINDS.get(kind).begin(server);
			if (ready == null) return;
			preparing = "";
			if (ready) { for (ServerPlayer p : server.getPlayerList().getPlayers()) Events.sendNow(p); return; }
			// No place for this one: another one in two minutes.
			PLAN.set(server, new Plan(now + 2 * Clock.MINUTE, plan.ended, kind, plan.night));
			return;
		}
		if (!Schedule.enough(playing(server).size(), outside(server).size())) return;
		long time = server.overworld().getDayTime();
		if (Schedule.dusk(time) && plan.night != time / Clock.DAY) {
			PLAN.set(server, plan = new Plan(plan.next, plan.ended, plan.last, time / Clock.DAY));
			if (server.overworld().getDifficulty() != Difficulty.PEACEFUL && Schedule.moonNight(time, now - plan.ended, RANDOM.nextDouble())) { preparing = "moon"; return; }
		}
		if (now >= plan.next) preparing = Schedule.pick(plan.last, RANDOM.nextDouble());
	}

	private static void over(MinecraftServer server, String kind) {
		long now = Clock.now(server);
		PLAN.set(server, new Plan(now + Schedule.gap(RANDOM.nextDouble()), now, kind, PLAN.get(server).night));
		for (ServerPlayer p : server.getPlayerList().getPlayers()) Events.sendNow(p);
	}

	/** For whoever runs the server: start one now, with the button in the app. Returns what to tell them. */
	public static String force(MinecraftServer server, String kind) {
		if (kind.equals("print")) return Reporter.print(server) ? "Printed." : "Nothing has happened yet. There must be a story first.";
		if (kind.equals("stop")) {
			String runs = running(server);
			preparing = "";
			if (runs.isEmpty()) return "Nothing is going on.";
			KINDS.get(runs).stop(server);
			over(server, runs);
			return "Stopped.";
		}
		if (!KINDS.containsKey(kind)) return "";
		if (!running(server).isEmpty() || !preparing.isEmpty()) return "One at a time. Stop the other one first.";
		if (outside(server).isEmpty()) return "Somebody has to be in the overworld.";
		if (kind.equals("moon") && !Schedule.night(server.overworld().getDayTime())) return "Only at night.";
		if (kind.equals("moon") && server.overworld().getDifficulty() == Difficulty.PEACEFUL) return "There are no monsters on Peaceful.";
		preparing = kind;
		return "It is on its way.";
	}

	// ---- places ----

	static Route.Spot middle(MinecraftServer server) {
		List<ServerPlayer> all = outside(server);
		return new Route.Spot(all.stream().mapToDouble(ServerPlayer::getX).average().orElse(0), all.stream().mapToDouble(ServerPlayer::getZ).average().orElse(0));
	}

	/** Everybody's territory and the spawn, with some room around them. */
	static List<Route.Closed> closed(MinecraftServer server, int room) {
		List<Route.Closed> out = new ArrayList<>();
		for (GlobalPos g : Homes.all(server).values()) if (g.dimension() == Level.OVERWORLD) out.add(new Route.Closed(g.pos().getX(), g.pos().getZ(), Homes.RADIUS + room));
		GlobalPos spawn = server.overworld().getRespawnData().globalPos();
		if (spawn.dimension() == Level.OVERWORLD) out.add(new Route.Closed(spawn.pos().getX(), spawn.pos().getZ(), 40 + room));
		return out;
	}

	/** Whether there is sea or a river, without loading or making the land. */
	static boolean wet(ServerLevel level, double x, double z) {
		net.minecraft.core.Holder<Biome> b = level.getUncachedNoiseBiome((int) Math.floor(x) >> 2, level.getSeaLevel() >> 2, (int) Math.floor(z) >> 2);
		return b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_DEEP_OCEAN);
	}

	static boolean inside(ServerLevel level, double x, double z) { return level.getWorldBorder().isWithinBounds(BlockPos.containing(x, 64, z)); }
}
