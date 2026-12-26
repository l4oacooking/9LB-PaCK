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
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mixin that does not find its place is left out without a word, so that the game still starts. Then advancements and statistics would count inside again, pets would run away, and nobody would notice, except here. */
class MixinsTest {
	private static final Map<String, Class<?>> TARGETS = Map.of("EntityMixin", Entity.class, "PlayerAdvancementsMixin", PlayerAdvancements.class, "ServerPlayerMixin", ServerPlayer.class, "TamableAnimalMixin", TamableAnimal.class);

	@BeforeAll static void minecraft() { Mc.start(); }

	@Test void everyMixinFindsItsPlace() throws IOException, ReflectiveOperationException {
		JsonObject config;
		try (var in = MixinsTest.class.getResourceAsStream("/season.arena.mixins.json")) { config = JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject(); }
		Set<String> names = new HashSet<>();
		config.getAsJsonArray("mixins").forEach(n -> names.add(n.getAsString()));
		assertEquals(TARGETS.keySet(), names);
		int found = 0;
		for (String name : names) for (Method handler : Class.forName(config.get("package").getAsString() + "." + name, false, MixinsTest.class.getClassLoader()).getDeclaredMethods()) {
			Inject inject = handler.getAnnotation(Inject.class);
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
		assertEquals(6, found);
	}
}
