package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.MapLike;
import dev.season.Season;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mistake in the files of a dimension would keep every world from opening, so they are read here the way Minecraft reads them. */
class WorldsTest {
	private static HolderLookup.Provider lookup;

	@BeforeAll static void minecraft() {
		Mc.start();
		lookup = VanillaRegistries.createLookup();
	}

	private static JsonObject file(String path) throws IOException {
		try (var in = WorldsTest.class.getResourceAsStream("/data/season/" + path)) { return JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject(); }
	}

	@Test void dimensionTypes() throws IOException {
		RegistryOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
		for (String name : List.of("arena_wild", "arena_void")) {
			DimensionType t = DimensionType.DIRECT_CODEC.parse(ops, file("dimension_type/" + name + ".json")).getOrThrow();
			assertEquals(-64, t.minY());
			assertEquals(384, t.height());
			assertTrue(t.hasFixedTime() && t.hasSkyLight());
			assertEquals("season:" + name, file("dimension/" + name + ".json").get("type").getAsString());
		}
	}

	@Test void generators() throws IOException {
		RegistryOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
		ChunkGenerator.CODEC.parse(ops, file("dimension/arena_wild.json").get("generator")).getOrThrow();
		JsonObject own = file("dimension/arena_void.json").getAsJsonObject("generator");
		assertEquals("season:arena_copy", own.get("type").getAsString());
		CopyGenerator.CODEC.decode(ops, MapLike.forMap(own.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> ops.createString(e.getKey()), java.util.Map.Entry::getValue)), ops)).getOrThrow();
	}

	/** Otherwise everybody who opens their own world is asked to make a backup, every time. */
	@Test void noWarningBecauseOfOurWorlds() {
		WorldDimensions normal = lookup.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value().createWorldDimensions();
		LevelStem some = normal.get(LevelStem.OVERWORLD).orElseThrow();
		var usual = new java.util.HashMap<>(normal.dimensions());
		usual.put(ResourceKey.create(Registries.LEVEL_STEM, Season.id("arena_wild")), new LevelStem(some.type(), some.generator()));
		usual.put(ResourceKey.create(Registries.LEVEL_STEM, Season.id("arena_void")), new LevelStem(some.type(), some.generator()));
		var none = new MappedRegistry<LevelStem>(Registries.LEVEL_STEM, Lifecycle.stable());
		none.freeze();
		var baked = new WorldDimensions(usual).bake(none);
		assertNotEquals(Lifecycle.stable(), baked.lifecycle(), "without the mixin there is a warning; if not, the mixin can go");
		assertTrue(Arena.onlyOurs(new RegistryAccess.ImmutableRegistryAccess(List.of(baked.dimensions(), types("season", "minecraft")))));
		assertFalse(Arena.onlyOurs(new RegistryAccess.ImmutableRegistryAccess(List.of(baked.dimensions(), types("season", "other")))), "other mods' kinds of dimensions still warn");
		usual.put(ResourceKey.create(Registries.LEVEL_STEM, Identifier.fromNamespaceAndPath("other", "one")), new LevelStem(some.type(), some.generator()));
		assertFalse(Arena.onlyOurs(new WorldDimensions(usual).bake(none).dimensionsRegistryAccess()), "other mods' dimensions still warn");
	}
	/** Kinds of dimensions as they are after reading data packs: everything that is not Minecraft's own is experimental. */
	private static MappedRegistry<DimensionType> types(String... from) {
		var all = new MappedRegistry<DimensionType>(Registries.DIMENSION_TYPE, Lifecycle.stable());
		var some = lookup.lookupOrThrow(Registries.DIMENSION_TYPE).listElements().iterator();
		for (String mod : from) all.register(ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.fromNamespaceAndPath(mod, "some")), some.next().value(), new RegistrationInfo(Optional.empty(), mod.equals("minecraft") ? Lifecycle.stable() : Lifecycle.experimental()));
		return all;
	}

	@Test void everythingInTheChestsExists() {
		for (List<Loot.Thing> all : List.of(Loot.WEAPONS, Loot.ARMOUR, Loot.FOOD, Loot.EXTRAS)) for (Loot.Thing t : all) {
			assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(t.item())), t.item());
			assertTrue(t.max() <= BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(t.item())).getDefaultMaxStackSize(), t.item());
		}
	}

	@Test void chestsAreWorthIt() {
		SplittableRandom random = new SplittableRandom(5);
		Set<String> food = new HashSet<>(), good = new HashSet<>(), seen = new HashSet<>();
		Loot.FOOD.forEach(t -> food.add(t.item()));
		for (List<Loot.Thing> all : List.of(Loot.WEAPONS, Loot.ARMOUR, Loot.FOOD, Loot.EXTRAS)) for (Loot.Thing t : all) if (t.good()) good.add(t.item());
		int plainGood = 0, best = 0;
		for (int i = 0; i < 4000; i++) for (boolean middle : new boolean[] { false, true }) {
			List<Loot.Pick> chest = Loot.chest(random, middle);
			assertTrue(chest.stream().anyMatch(p -> food.contains(p.item())), "always something to eat");
			assertTrue(chest.size() >= 3 && chest.size() <= 10);
			if (chest.stream().anyMatch(p -> p.item().endsWith("bow"))) assertTrue(chest.stream().anyMatch(p -> p.item().endsWith("arrow")), "no bow without arrows");
			for (Loot.Pick p : chest) { seen.add(p.item()); if (good.contains(p.item())) { if (middle) best++; else plainGood++; } }
		}
		assertEquals(0, plainGood, "the good things are only in the middle");
		assertTrue(best > 4000, "about one good thing or more in every chest there");
		assertTrue(seen.containsAll(List.of("trident", "golden_apple", "tnt", "leather_boots")));
	}
}
