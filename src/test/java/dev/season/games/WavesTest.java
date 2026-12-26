package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.Waves.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

class WavesTest {
	private static int danger(int wave, int players, boolean own) { return Waves.monsters(wave, players, own).stream().mapToInt(k -> k.danger).sum(); }

	@Test void everyWaveIsHarderThanTheOneBefore() {
		for (boolean own : new boolean[] {false, true}) for (int players = 1; players <= 10; players++) for (int w = 2; w <= Waves.last(); w++)
			assertTrue(danger(w, players, own) > danger(w - 1, players, own), "wave " + w + " with " + players + ": " + danger(w, players, own) + " after " + danger(w - 1, players, own));
	}

	@Test void moreOfThemForMorePlayersAndBetterArmour() {
		for (int w = 1; w <= Waves.last(); w++) {
			assertTrue(danger(w, 6, false) > danger(w, 3, false));
			assertTrue(danger(w, 3, true) > danger(w, 3, false));
			assertTrue(Waves.monsters(w, 10, true).size() <= 90, "the server has to carry them: " + Waves.monsters(w, 10, true).size());
		}
	}

	@Test void aloneItCanBeDone() { for (int w = 1; w <= Waves.last(); w++) assertTrue(Waves.monsters(w, 1, false).size() <= 10, w + ": " + Waves.monsters(w, 1, false)); }

	@Test void theBigOneComesAtTheEnd() {
		for (int w = 1; w < Waves.last(); w++) assertFalse(Waves.monsters(w, 8, true).contains(Kind.RAVAGER));
		assertEquals(Kind.RAVAGER, Waves.monsters(Waves.last(), 1, false).getFirst());
		assertEquals(3, Waves.monsters(Waves.last(), 8, true).stream().filter(k -> k == Kind.RAVAGER).count());
	}

	@Test void theChestIsNeverTooFull() {
		List<String> single = List.of("minecraft:iron_leggings", "minecraft:iron_boots", "minecraft:diamond_sword", "minecraft:diamond_chestplate", "minecraft:totem_of_undying", "season:healing");
		for (int w = 0; w < Waves.last(); w++) {
			int slots = 0;
			for (Waves.Loot l : Waves.loot(w)) { assertTrue(l.count(1) >= 1); slots += single.contains(l.item()) ? l.count(8) : (l.count(8) + 63) / 64; }
			assertTrue(slots <= 27, "after wave " + w + ": " + slots);
		}
	}

	@Test void thePrizeGrowsWithEveryWave() {
		assertEquals(0, Waves.bonus(0));
		for (int w = 1; w < Waves.last(); w++) assertTrue(Waves.bonus(w + 1) - Waves.bonus(w) > Waves.bonus(w) - Waves.bonus(w - 1));
		assertEquals(275, Waves.bonus(Waves.last()));
	}
}
