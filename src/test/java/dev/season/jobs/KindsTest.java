package dev.season.jobs;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Every word in the table of jobs is something this version of Minecraft knows. */
class KindsTest {
	@BeforeAll static void game() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test void everythingExists() {
		for (Kind k : Kinds.all()) {
			assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(k.icon())), k.id() + ": no item " + k.icon());
			String[] parts = k.bring() ? new String[] { "item", k.what() } : k.what().split("/", 2);
			for (String what : parts[1].split(",")) {
				if (what.startsWith("#")) continue;
				Identifier id = Identifier.withDefaultNamespace(what);
				assertTrue(switch (parts[0]) {
					case "item", "used" -> BuiltInRegistries.ITEM.containsKey(id);
					case "mined", "ore" -> BuiltInRegistries.BLOCK.containsKey(id);
					case "ripe" -> BuiltInRegistries.BLOCK.getValue(id) instanceof net.minecraft.world.level.block.CropBlock;
					case "killed", "bred" -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
					case "custom" -> BuiltInRegistries.CUSTOM_STAT.containsKey(id);
					case "place" -> java.util.Set.of("nether", "deep").contains(what);
					default -> false;
				}, k.id() + ": there is no " + parts[0] + " " + what);
			}
		}
	}
}
