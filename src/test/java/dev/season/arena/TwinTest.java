package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What comes along into the copy of the world, and what stays at home. */
class TwinTest {
	private static final UUID ONE = new UUID(1, 2), TWO = new UUID(3, 4);

	@BeforeAll static void minecraft() { Mc.start(); }

	private static CompoundTag creature(String id, UUID who) {
		CompoundTag c = new CompoundTag();
		c.putString("id", id);
		c.store("UUID", UUIDUtil.CODEC, who);
		return c;
	}
	private static UUID who(CompoundTag c) { return c.read("UUID", UUIDUtil.CODEC).orElseThrow(); }

	@Test void aCopyHasANameOfItsOwnAndTheRealOneIsNotTouched() {
		CompoundTag cow = creature("minecraft:cow", ONE), before = cow.copy(), twin = Twin.creature(cow, u -> true);
		assertEquals(before, cow);
		assertNotEquals(ONE, who(twin));
		assertEquals(Twin.of(ONE), who(twin));
		assertEquals(ONE, Twin.of(Twin.of(ONE)));
		assertNotEquals(Twin.of(ONE), Twin.of(TWO));
	}

	@Test void nobodyComesTwice() {
		Set<UUID> seen = new HashSet<>();
		assertNotNull(Twin.creature(creature("minecraft:cow", ONE), seen::add));
		assertNull(Twin.creature(creature("minecraft:cow", ONE), seen::add));
	}

	@Test void whatBelongsToTheRealWorldStaysThere() {
		for (String id : new String[] { "minecraft:wither", "minecraft:ender_dragon", "minecraft:ender_pearl", "season:worker", "groovebox:seat", "" }) assertNull(Twin.creature(creature(id, ONE), u -> true), id);
		CompoundTag marked = creature("minecraft:oak_boat", ONE);
		ListTag tags = new ListTag();
		tags.add(StringTag.valueOf("season_events_boat"));
		marked.put("Tags", tags);
		assertNull(Twin.creature(marked, u -> true));
		CompoundTag money = creature("minecraft:item", ONE), item = new CompoundTag();
		item.putString("id", "season:events_money_bag");
		money.put("Item", item);
		assertNull(Twin.creature(money, u -> true));
	}

	@Test void whoeverRidesAndWhoeverIsHeldComesAlong() {
		CompoundTag horse = creature("minecraft:horse", ONE), leash = new CompoundTag();
		ListTag riders = new ListTag();
		riders.add(creature("minecraft:zombie", TWO));
		riders.add(creature("minecraft:player", new UUID(5, 6)));
		horse.put("Passengers", riders);
		leash.store("UUID", UUIDUtil.CODEC, TWO);
		horse.put("leash", leash);
		CompoundTag twin = Twin.creature(horse, u -> true);
		assertEquals(1, twin.getListOrEmpty("Passengers").size());
		assertEquals(Twin.of(TWO), who((CompoundTag) twin.getListOrEmpty("Passengers").get(0)));
		assertEquals(Twin.of(TWO), twin.getCompoundOrEmpty("leash").read("UUID", UUIDUtil.CODEC).orElseThrow());
	}

	@Test void aVillagerLooksForTheirBedInTheCopy() {
		CompoundTag v = creature("minecraft:villager", ONE), brain = new CompoundTag(), memories = new CompoundTag(), home = new CompoundTag(), hell = new CompoundTag(), a = new CompoundTag(), b = new CompoundTag();
		a.putString("dimension", "minecraft:overworld");
		b.putString("dimension", "minecraft:the_nether");
		home.put("value", a);
		hell.put("value", b);
		memories.put("minecraft:home", home);
		memories.put("minecraft:job_site", hell);
		brain.put("memories", memories);
		v.put("Brain", brain);
		CompoundTag m = Twin.creature(v, u -> true).getCompoundOrEmpty("Brain").getCompoundOrEmpty("memories");
		assertEquals("season:arena_here", m.getCompoundOrEmpty("minecraft:home").getCompoundOrEmpty("value").getStringOr("dimension", ""));
		assertEquals("minecraft:the_nether", m.getCompoundOrEmpty("minecraft:job_site").getCompoundOrEmpty("value").getStringOr("dimension", ""));
	}

	@Test void aShopOfSomebodyIsNobodysInTheCopy() {
		CompoundTag chunk = new CompoundTag(), shop = new CompoundTag(), chest = new CompoundTag();
		ListTag all = new ListTag();
		shop.putString("id", "season:market_display");
		shop.putString("owner", "somebody");
		shop.putString("goods", "bread");
		chest.putString("id", "minecraft:chest");
		chest.putString("owner", "is a word of another mod");
		all.add(shop);
		all.add(chest);
		chunk.put("block_entities", all);
		assertTrue(Twin.chunk(chunk));
		assertFalse(shop.contains("owner"));
		assertTrue(shop.contains("goods"));
		assertTrue(chest.contains("owner"));
		assertFalse(Twin.chunk(chunk), "nothing left to change");
	}

	/** With Lithium a block that is set through the world asks its neighbours, and one that is just being made held up the server for up to 5 seconds (found with 8 players, 2026-12-27). */
	@Test void bringingAPieceUpToDateNeverWaitsForAnother() throws java.io.IOException {
		String code;
		try (var in = Mirror.class.getResourceAsStream("Mirror.class")) { code = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1); }
		assertTrue(code.contains("\0\15setBlockState"), "the test looks for names as they are written in the class");
		assertFalse(code.contains("\0\10setBlock"), "Level.setBlock");
	}
}
