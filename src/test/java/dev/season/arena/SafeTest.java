package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The files on the disk and the messages, with the real Minecraft classes. */
class SafeTest {
	@TempDir Path dir;
	private static final UUID ANNA = new UUID(1, 1), BEN = new UUID(2, 2);

	@BeforeAll static void minecraft() { Mc.start(); }

	private static CompoundTag things(int n) {
		CompoundTag all = new CompoundTag();
		NbtUtils.addCurrentDataVersion(all);
		all.putInt("XpLevel", n);
		all.putFloat("Health", 13.5F);
		ListTag list = new ListTag();
		for (int i = 0; i < 30; i++) { CompoundTag s = new CompoundTag(); s.putByte("Slot", (byte) i); s.putString("id", "minecraft:diamond"); s.putInt("count", i + 1); list.add(s); }
		all.put("Inventory", list);
		return all;
	}

	@Test void whatIsWrittenIsReadBack() throws IOException {
		Safe safe = new Safe(null, dir.resolve("deep/season_arena"));
		assertTrue(safe.all().isEmpty());
		assertNull(safe.read(ANNA));
		safe.write(ANNA, new Vault.Kept<>(77, things(5)));
		safe.write(BEN, new Vault.Kept<>(78, things(6)));
		assertEquals(new Vault.Kept<>(77L, things(5)), new Safe(null, dir.resolve("deep/season_arena")).read(ANNA));
		assertEquals(Set.of(ANNA, BEN), Set.copyOf(safe.all()));
		safe.done(ANNA, 77);
		assertNull(safe.read(ANNA));
		assertEquals(Set.of(BEN), Set.copyOf(safe.all()));
		safe.done(ANNA, 77);
	}

	@Test void aBrokenFileHasACopy() throws IOException {
		Safe safe = new Safe(null, dir);
		safe.write(ANNA, new Vault.Kept<>(1, things(9)));
		Files.write(dir.resolve(ANNA + ".nbt"), new byte[] { 1, 2, 3 });
		assertEquals(9, safe.read(ANNA).all().getIntOr("XpLevel", 0));
		Files.write(dir.resolve(ANNA + ".copy.nbt"), new byte[] { 1, 2, 3 });
		assertThrows(IOException.class, () -> safe.read(ANNA), "both broken: an error, never \"nothing kept\"");
	}

	@Test void oldOnesAreKeptForAWhile() throws Exception {
		Safe safe = new Safe(null, dir);
		for (int i = 1; i <= 14; i++) { safe.write(ANNA, new Vault.Kept<>(i, things(i))); safe.done(ANNA, i); Thread.sleep(2); }
		safe.write(BEN, new Vault.Kept<>(99, things(1)));
		safe.done(BEN, 99);
		try (var files = Files.list(dir.resolve("done"))) { assertEquals(11, files.count(), "ten of Anna, one of Ben"); }
		assertTrue(safe.all().isEmpty(), "old ones do not count as kept");
	}

	/** The real files under the real state machine. */
	@Test void throughTheVault() throws IOException {
		class Person implements Vault.Person<CompoundTag> {
			CompoundTag has = things(20);
			long last;
			@Override public UUID id() { return ANNA; }
			@Override public CompoundTag everything() { return has.copy(); }
			@Override public void become(CompoundTag all) { has = all.copy(); }
			@Override public long last() { return last; }
			@Override public void last(long number) { last = number; }
			@Override public void save() {}
		}
		Person anna = new Person();
		new Vault<>(new Safe(null, dir), () -> 5L, (w, e) -> fail(w, e)).take(anna, home -> new CompoundTag());
		assertTrue(anna.has.isEmpty());
		Vault<CompoundTag> after = new Vault<>(new Safe(null, dir), () -> 6L, (w, e) -> fail(w, e));
		after.open();
		assertTrue(after.giveBack(anna));
		assertEquals(things(20), anna.has);
		assertFalse(after.holds(ANNA));
	}

	@Test void messagesSurviveTheWay() {
		ItemStack icon = new ItemStack(Items.GOLDEN_APPLE);
		same(Talk.Call.CODEC, Talk.Call.NONE);
		same(Talk.Call.CODEC, new Talk.Call(Talk.Stage.ASK, "Hunger games", "Run", icon, "Ben", true, 1, 250, 1000, 2300, 812, 1200, 40, 2, List.of(ANNA, BEN), 1, true, "Put on a chestplate."));
		same(Talk.Wings.CODEC, new Talk.Wings(true));
		same(Talk.Inside.CODEC, Talk.Inside.NONE);
		same(Talk.Inside.CODEC, new Talk.Inside(Talk.Role.HUNTS, "Last one alive", 0, 5000, true, List.of(BEN)));
		same(Talk.Board.CODEC, new Talk.Board(List.of("Alive: 3", "Border: 40 s")));
		same(Talk.Point.CODEC, new Talk.Point(true, new Vec3(1_000_008.5, 70, -12), "Anna"));
		same(Talk.Press.CODEC, new Talk.Press(Talk.Click.WATCH, BEN));
		same(Talk.Start.CODEC, new Talk.Start("hunger_games", false, 3, 1000));
		same(Talk.State.CODEC, new Talk.State(List.of(new Talk.Kind("a", "A", "Rules", icon, 2, 10, 2, 1, 48000, 1000, List.of(new Game.Choice("One", "First", "Two", "Second", 4)), List.of("Rules", "Others"))), List.of(new Talk.Past("A", ItemStack.EMPTY, 5, List.of("Anna"), 3, 300)), List.of(new Talk.Best(ANNA, "Anna", 2, 5, 900)), 4, 1234));
	}
	private static <T> void same(StreamCodec<RegistryFriendlyByteBuf, T> codec, T message) {
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		RegistryFriendlyByteBuf a = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries), b = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
		codec.encode(a, message);
		byte[] sent = ByteBufUtil.getBytes(a);
		codec.encode(b, codec.decode(a));
		assertEquals(0, a.readableBytes(), "everything was read");
		assertArrayEquals(sent, ByteBufUtil.getBytes(b));
	}
}
