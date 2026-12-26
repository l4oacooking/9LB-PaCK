package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class PocketsTest {
	private static Pockets.Thing t(String kind, String name, int n) { return new Pockets.Thing(kind, name, n); }

	@Test void fortyDiamonds() {
		Pockets.Best b = Pockets.best(List.of(t("cobblestone", "Cobblestone", 64), t("diamond", "Diamond", 30), t("diamond", "Diamond", 10), t("bread", "Bread", 12)));
		assertEquals("40 diamonds", b.phrase());
		assertTrue(b.worth() >= Pockets.RICH);
	}

	@Test void stonesAreNoStory() {
		assertTrue(Pockets.best(List.of(t("cobblestone", "Cobblestone", 640), t("dirt", "Dirt", 64))).worth() < Pockets.RICH);
		assertEquals(0, Pockets.best(List.of()).worth());
		assertEquals("", Pockets.best(List.of()).phrase());
	}

	@Test void articles() {
		assertTrue(Pockets.article("elytra").startsWith("an "));
		assertTrue(Pockets.article("beacon").startsWith("a "));
	}
}
