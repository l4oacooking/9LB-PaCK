package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mixin that does not find its place is left out without a word, so that the game still starts. Then advancements and statistics would count inside again, pets would run away, and nobody would notice, except here. */
class MixinsTest {
	private static final Map<String, Class<?>> TARGETS = Map.ofEntries(Map.entry("EntityMixin", Entity.class), Map.entry("PlayerAdvancementsMixin", PlayerAdvancements.class), Map.entry("ServerPlayerMixin", ServerPlayer.class), Map.entry("TamableAnimalMixin", TamableAnimal.class),
		// The copy of the world.
		Map.entry("ChunkMapMixin", ChunkMap.class), Map.entry("ExplosionMixin", ExplosionDamageCalculator.class), Map.entry("LevelChunkMixin", LevelChunk.class), Map.entry("PlayerChunkSenderMixin", PlayerChunkSender.class), Map.entry("ServerLevelMixin", ServerLevel.class),
		Map.entry("PrepareSpawnTaskMixin", PrepareSpawnTask.class), Map.entry("ServerPlayerHopMixin", ServerPlayer.class), Map.entry("SimpleRegionStorageMixin", SimpleRegionStorage.class),
		Map.entry("ChunkMapAccess", ChunkMap.class), Map.entry("EntitiesAccess", PersistentEntitySectionManager.class), Map.entry("EntityStorageAccess", EntityStorage.class), Map.entry("LevelAccess", ServerLevel.class), Map.entry("ServerAccess", MinecraftServer.class));

	@BeforeAll static void minecraft() { Mc.start(); }

	@Test void everyMixinFindsItsPlace() throws IOException, ReflectiveOperationException {
		JsonObject config;
		try (var in = MixinsTest.class.getResourceAsStream("/season.arena.mixins.json")) { config = JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject(); }
		Set<String> names = new HashSet<>();
		config.getAsJsonArray("mixins").forEach(n -> names.add(n.getAsString()));
		assertEquals(TARGETS.keySet(), names);
		int found = 0, fields = 0, redirects = 0, variables = 0;
		for (String name : names) for (Method handler : Class.forName(config.get("package").getAsString() + "." + name, false, MixinsTest.class.getClassLoader()).getDeclaredMethods()) {
			Inject inject = handler.getAnnotation(Inject.class);
			Accessor field = handler.getAnnotation(Accessor.class);
			Redirect redirect = handler.getAnnotation(Redirect.class);
			if (field != null) {
				fields++;
				try { assertTrue(handler.getReturnType().isAssignableFrom(TARGETS.get(name).getDeclaredField(field.value()).getType()), name + ": " + field.value()); }
				catch (NoClassDefFoundError e) { assertEquals("ServerAccess", name, "only the game has every library of this one, and the tests on a server need all of it"); }
			}
			// What is in the middle of a method can only be seen in the game; the tests on a server do that.
			if (redirect != null) { String in = redirect.method()[0]; assertTrue(Arrays.stream(TARGETS.get(name).getDeclaredMethods()).anyMatch(m -> m.getName().equals(in.contains("(") ? in.substring(0, in.indexOf('(')) : in)), name + ": " + in); redirects++; }
			ModifyVariable variable = handler.getAnnotation(ModifyVariable.class);
			if (variable != null) { assertTrue(Arrays.stream(TARGETS.get(name).getDeclaredMethods()).anyMatch(m -> m.getName().equals(variable.method()[0])), name + ": " + variable.method()[0]); variables++; }
			if (inject == null) continue;
			String where = inject.method()[0], wanted = where.contains("(") ? where.substring(0, where.indexOf('(')) : where;
			List<Method> hits = Arrays.stream(TARGETS.get(name).getDeclaredMethods()).filter(m -> m.getName().equals(wanted)
				&& (!where.contains("(") || (wanted + MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString()).equals(where))).toList();
			assertEquals(1, hits.size(), name + ": " + where);
			// The handler takes the same things and then the way to cancel it.
			Class<?>[] theirs = hits.getFirst().getParameterTypes(), ours = handler.getParameterTypes();
			assertArrayEquals(theirs, Arrays.copyOf(ours, ours.length - 1), handler.getName());
			assertEquals(hits.getFirst().getReturnType() == void.class ? CallbackInfo.class : CallbackInfoReturnable.class, ours[ours.length - 1], handler.getName());
			found++;
		}
		assertEquals(20, found);
		assertEquals(9, fields);
		assertEquals(2, redirects);
		assertEquals(1, variables);
	}
}
