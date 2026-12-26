package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What is saved with the world comes back the same. */
class SavedTest {
	private static <T> void same(Codec<T> codec, T value) { assertEquals(value, codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow()).getOrThrow()); }

	@Test void everythingComesBack() {
		same(Loan.CODEC, new Loan(77, 5000, 5999));
		same(Lot.CODEC.listOf(), Lot.add(Lot.add(List.of(), 5, 81), 9_000_000_000L, 186_624));
		same(Wish.CODEC.listOf(), List.of(new Wish("iron", 24_000, 48_000), new Wish("wheat", 96_000, 120_000)));
	}

	@Test void aLoanWithoutADateStillLoads() { assertEquals(new Loan(0, 100, 120), Loan.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"borrowed\": 100, \"owes\": 120}")).getOrThrow()); }
}
