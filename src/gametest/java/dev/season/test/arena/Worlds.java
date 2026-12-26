package dev.season.test.arena;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.season.Season;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

/**
 * Minecraft's server for tests builds its dimensions from a fixed list and never reads the ones in data packs, so the two worlds for tournaments would be missing.
 * This makes them from the same files and in the same way as a normal server does. Every test class that starts a tournament calls {@link #init} in its constructor.
 */
public final class Worlds {
	private static boolean done;
	private Worlds() {}

	public static void init() {
		if (done) return;
		done = true;
		// The server for tests is a flat world in which slimes appear at any time. Whoever is killed by one at home cannot be in the tournament the test is about.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, server));
		ServerLifecycleEvents.SERVER_STARTED.register(server -> { for (String name : List.of("arena_wild", "arena_void")) try { make(server, name); } catch (Exception e) { throw new IllegalStateException("Cannot make the dimension " + name, e); } });
	}

	@SuppressWarnings("unchecked") private static <T> T get(MinecraftServer server, String name) throws ReflectiveOperationException {
		Field f = MinecraftServer.class.getDeclaredField(name);
		f.setAccessible(true);
		return (T) f.get(server);
	}

	private static void make(MinecraftServer server, String name) throws Exception {
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Season.id(name));
		if (server.getLevel(key) != null) return;
		LevelStem stem;
		try (var in = new InputStreamReader(Worlds.class.getResourceAsStream("/data/season/dimension/" + name + ".json"), StandardCharsets.UTF_8)) {
			stem = LevelStem.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), JsonParser.parseReader(in)).getOrThrow();
		}
		Map<ResourceKey<Level>, ServerLevel> levels = get(server, "levels");
		Executor executor = get(server, "executor");
		LevelStorageAccess storage = get(server, "storageSource");
		var data = server.getWorldData();
		ServerLevel level = new ServerLevel(server, executor, storage, new DerivedLevelData(data, data.overworldData()), key, stem, false, BiomeManager.obfuscateSeed(data.worldGenOptions().seed()), ImmutableList.of(), false, server.overworld().getRandomSequences());
		levels.put(key, level);
		level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
		server.getPlayerList().addWorldborderListener(level);
	}
}
