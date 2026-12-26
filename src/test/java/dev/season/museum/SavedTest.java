package dev.season.museum;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What is written into the world's folder and into messages comes back the same. */
class SavedTest {
	private static final UUID ANNA = new UUID(1, 2), BEN = new UUID(3, 4);
	private static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld")), NETHER = ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("the_nether"));
	private static RegistryAccess registries;

	@BeforeAll static void start() { Mc.start(); registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY); }

	private static GlobalPos at(int x, int y, int z) { return GlobalPos.of(WORLD, new BlockPos(x, y, z)); }
	private static <T> T saved(Codec<T> codec, T value) {
		// The way a world does it, through the bytes of a file.
		var ops = RegistryOps.create(NbtOps.INSTANCE, registries);
		CompoundTag file = new CompoundTag();
		file.put("data", codec.encodeStart(ops, value).getOrThrow());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			NbtIo.writeCompressed(file, out);
			return codec.parse(ops, NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray()), NbtAccounter.unlimitedHeap()).get("data")).getOrThrow();
		} catch (IOException e) { throw new UncheckedIOException(e); }
	}
	private static <T> T sent(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
		codec.encode(buf, value);
		T back = codec.decode(buf);
		assertEquals(0, buf.readableBytes(), "everything is read");
		return back;
	}

	@Test void theMuseum() {
		Ledger l = Ledger.EMPTY;
		for (String id : List.of("minecraft:nether_star", "minecraft:coal", "minecraft:goat_horn/ponder_goat_horn", "minecraft:apple")) l = l.with(Exhibit.of(id), id.length() % 2 == 0 ? ANNA : BEN, 5000 + id.length());
		Halls.Hall h = new Halls.Hall(Optional.of(at(1, 64, -7)), Optional.of(at(3, 64, -7)), new Ledger(l.finds(), 25), List.of(new Halls.Shown(at(2, 64, -7), "minecraft:coal", ANNA)));
		Halls.Hall back = saved(Halls.Hall.CODEC, h);
		assertEquals(h, back);
		assertEquals(new ArrayList<>(h.ledger().finds().keySet()), new ArrayList<>(back.ledger().finds().keySet()), "in the order they were found");
		assertEquals(Halls.Hall.EMPTY, saved(Halls.Hall.CODEC, Halls.Hall.EMPTY));
		assertEquals(Halls.Hall.EMPTY, Halls.Hall.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow());
	}

	@Test void whatBelongsToTheMuseum() {
		Halls.Hall h = new Halls.Hall(Optional.of(at(100, 64, 100)), Optional.empty(), Ledger.EMPTY, List.of());
		assertTrue(h.has(at(148, 64, 52)), "48 blocks is still in");
		assertFalse(h.has(at(149, 64, 100)));
		assertFalse(h.has(at(100, 113, 100)), "also upwards");
		assertFalse(h.has(GlobalPos.of(NETHER, new BlockPos(100, 64, 100))), "another world");
		assertFalse(Halls.Hall.EMPTY.has(at(0, 0, 0)), "no desk, no museum");
	}

	private static Hunt hunt() { return new Hunt(7, ANNA, at(10, 50, 20), "Old Tom's gold", "Two lines\nof riddle", 24000, "Deep in the ground", "A short walk north of the town", new Sketch.Mark(40.5, 33.25, true, -20, 90), Hunt.State.OPEN, Optional.empty(), List.of(ANNA)); }

	@Test void hunts() {
		assertEquals(hunt(), saved(Hunt.CODEC, hunt()));
		Hunt found = hunt().seenBy(BEN).seenBy(BEN).found(new Hunt.Found(BEN, 30000, List.of(new ItemStack(Items.DIAMOND, 99))));
		assertEquals(List.of(ANNA, BEN), found.seen(), "nobody is told twice");
		Hunt back = saved(Hunt.CODEC, found);
		assertEquals(Hunt.State.FOUND, back.state());
		assertEquals(BEN, back.found().orElseThrow().who());
		assertTrue(ItemStack.matches(new ItemStack(Items.DIAMOND, 99), back.found().orElseThrow().things().getFirst()));
		assertEquals(hunt().mark(), back.mark());
		assertFalse(hunt().takenBack().open());
	}

	@Test void onlyTheRightLockFits() {
		assertTrue(hunt().fits(at(10, 50, 20)));
		assertFalse(hunt().fits(at(10, 51, 20)), "a chest somewhere else with the same number");
		assertFalse(hunt().fits(GlobalPos.of(NETHER, new BlockPos(10, 50, 20))));
		assertFalse(hunt().takenBack().fits(at(10, 50, 20)), "it is over");
	}

	/** Somebody who hides and digs up the same thing all day must not push the others' hunts out of the app. */
	@Test void openHuntsAreNeverForgotten() {
		List<Hunt> all = new ArrayList<>();
		for (int i = 0; i < 300; i++) {
			Hunt h = new Hunt(1000 - i, ANNA, at(i, 50, 0), "" + i, "", 0, "", "", hunt().mark(), Hunt.State.OPEN, Optional.empty(), List.of());
			all.add(i % 10 == 9 ? h : i % 10 == 8 ? h.found(new Hunt.Found(BEN, 1, List.of())) : h.takenBack());
		}
		List<Hunt> left = Hunt.trimmed(all, 20, 5);
		assertEquals(30, left.stream().filter(Hunt::open).count(), "open ones");
		assertEquals(20, left.stream().filter(h -> h.state() == Hunt.State.FOUND).count(), "found ones");
		assertEquals(all.subList(0, 5), left.stream().filter(h -> h.state() == Hunt.State.TAKEN_BACK).toList(), "the newest of those that were taken back");
		assertEquals(left, all.stream().filter(left::contains).toList(), "still in the same order");
	}

	/** One stack that cannot be written down would stop the whole world from being saved. */
	@Test void whatWasInsideCanAlwaysBeWrittenDown() {
		Hunt h = hunt().found(new Hunt.Found(BEN, 1, List.of(new ItemStack(Items.DIAMOND_SWORD, 99), new ItemStack(Items.EMERALD))));
		assertEquals(99, saved(Hunt.CODEC, h).found().orElseThrow().things().getFirst().getCount());
		// A thing of a mod that is not there any more.
		JsonElement json = Hunt.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), h).getOrThrow();
		Hunt back = Hunt.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), JsonParser.parseString(json.toString().replace("minecraft:emerald", "season:gone"))).getOrThrow();
		assertEquals(BEN, back.found().orElseThrow().who(), "who found it is still known");
	}

	@Test void drawnLandsAreSaved() {
		byte[] land = Land.of((x, y) -> x % 5, (x, y) -> x + y).pack();
		Map<Integer, byte[]> back = saved(Hunts.LANDS_CODEC, Map.of(7, land, Integer.MAX_VALUE, new byte[0]));
		assertEquals(2, back.size());
		assertArrayEquals(land, back.get(7));
	}

	@Test void messages() {
		byte[] land = Land.of((x, y) -> 1, (x, y) -> x + y).pack();
		MuseumNet.Picture p = new MuseumNet.Picture(7, "Title", "Anna", "Riddle\nmore", land, hunt().mark(), "Deep", "", Hunt.State.TAKEN_BACK, "", 3, 0), q = sent(MuseumNet.Picture.CODEC, p);
		assertArrayEquals(land, q.land());
		assertEquals(p.mark(), q.mark());
		assertEquals(List.of(p.hunt(), p.title(), p.by(), p.riddle(), p.depth(), p.walk(), p.state(), p.finder(), p.day(), p.foundDay()), List.of(q.hunt(), q.title(), q.by(), q.riddle(), q.depth(), q.walk(), q.state(), q.finder(), q.day(), q.foundDay()));

		MuseumNet.State s = new MuseumNet.State(Optional.of(at(1, 2, 3)), 9, List.of(new MuseumNet.Entry("minecraft:coal", ANNA, 2, 20, "On a pedestal")), List.of(new MuseumNet.Dig(1, "A", ANNA, 1, Optional.of(BEN), 4, List.of(new ItemStack(Items.EMERALD, 5)), ""), new MuseumNet.Dig(2, "B", BEN, 1, Optional.empty(), 0, List.of(), "12, 40, -300")), Map.of(ANNA, "Anna", BEN, "Ben"));
		MuseumNet.State r = sent(MuseumNet.State.CODEC, s);
		assertEquals(s.desk(), r.desk());
		assertEquals(s.finds(), r.finds());
		assertEquals(s.names(), r.names());
		assertEquals(BEN, r.digs().get(0).finder().orElseThrow());
		assertTrue(ItemStack.matches(new ItemStack(Items.EMERALD, 5), r.digs().get(0).things().getFirst()));
		assertEquals(s.digs().get(1), r.digs().get(1));

		for (MuseumNet.Act a : MuseumNet.Act.values()) assertEquals(new MuseumNet.Do(a, new BlockPos(1, -60, 3)), sent(MuseumNet.Do.CODEC, new MuseumNet.Do(a, new BlockPos(1, -60, 3))));
		assertEquals(new MuseumNet.Bury("t", "r", true), sent(MuseumNet.Bury.CODEC, new MuseumNet.Bury("t", "r", true)));
		assertThrows(RuntimeException.class, () -> sent(MuseumNet.Bury.CODEC, new MuseumNet.Bury("x".repeat(101), "", true)), "far too long is thrown out before it is read");
	}

	/** A wrong name in the list of the wings would be a thing nobody can ever bring. */
	@Test void everythingOfMinecraftThatIsCollectedExists() {
		List<String> missing = Exhibit.all().stream().filter(e -> e.item().startsWith("minecraft:") && !BuiltInRegistries.ITEM.containsKey(Identifier.parse(e.item()))).map(Exhibit::id).toList();
		assertEquals(List.of(), missing);
		for (Wing w : Wing.values()) assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(w.icon)), w.icon);
	}
}
