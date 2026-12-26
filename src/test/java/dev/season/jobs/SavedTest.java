package dev.season.jobs;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What is written to disk comes back exactly: this is other people's money. */
class SavedTest {
	private static final UUID ANN = new UUID(7, 1), BOB = new UUID(7, 2);

	@BeforeAll static void game() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static <T> Tag write(Codec<T> codec, T value) { return codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(); }
	private static <T> void same(Codec<T> codec, T value) { assertEquals(value, codec.parse(NbtOps.INSTANCE, write(codec, value)).getOrThrow()); }

	@Test void boards() { same(BankJobs.BOARD, new Board(List.of(new Board.Job(4, "boat", 1000, 99_999, 160, 71_000), new Board.Job(5, "gone_in_a_later_version", 3, 1, 50, 2)), 6, 20_448, 31, 20_449, 18_001, "jump")); }

	@Test void orders() { same(Orders.BOOK, new Orders.Book(9, List.of(new Order(8, ANN, "minecraft:sand", Order.MOST, 33_333, 1_000_000_000_000L), new Order(2, BOB, "othermod:gone", 1, 0, 1)))); }

	@Test void bounties() {
		same(Bounties.BOOK, new Bounties.Book(5, List.of(new Bounty(3, BOB, ANN, 700, true, true, 1234, 0), new Bounty(4, ANN, BOB, 1_000_000_000_000L, false, false, 72_000, 9)), Map.of(ANN, new Bounties.Ended(500, "Bob"), BOB, new Bounties.Ended(200, ""))));
	}

	/** Everything that could be added later has a default, so a world from an earlier version loads. */
	@Test void whatIsNotThereYetHasADefault() {
		CompoundTag b = (CompoundTag) write(BankJobs.BOARD, new Board(List.of(new Board.Job(1, "boat", 1000, 0, 160, 5)), 1, -1, 0, -1));
		for (String key : List.of("next", "last_day", "done", "told", "rest", "just")) b.remove(key);
		assertEquals(new Board(List.of(new Board.Job(1, "boat", 1000, 0, 160, 5)), 1, -1, 0, -1), BankJobs.BOARD.parse(NbtOps.INSTANCE, b).getOrThrow());
	}

	@Test void onlyThingsWithOneMeaningCanBeOrdered() {
		assertTrue(Orders.allowed(Items.SAND) && Orders.allowed(Items.CAKE) && Orders.allowed(Items.ELYTRA));
		for (var i : List.of(Items.AIR, Items.POTION, Items.ENCHANTED_BOOK, Items.PLAYER_HEAD, Items.COW_SPAWN_EGG, Items.BEDROCK)) assertFalse(Orders.allowed(i), i.toString());
	}
}
