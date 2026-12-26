package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class FishScaleTest {
	@Test void tripleFromTheFirstToTheLast() {
		assertEquals(6 * FishScale.DOLLAR, FishScale.pay(2, 1));
		assertEquals(36 * FishScale.DOLLAR, FishScale.pay(1.2, 10), "no cent is lost to rounding");
		assertEquals(FishScale.ICE * 6 * FishScale.DOLLAR, FishScale.pay(2, FishScale.ICE), "the promise is triple for all that are fresh");
	}

	@Test void oneByOneOrAllAtOnceIsTheSame() {
		long single = 0;
		for (int i = 0; i < 100; i++) single += FishScale.pay(1.4, 1);
		assertEquals(FishScale.pay(1.4, 100), single);
		assertEquals(0, FishScale.pay(3, 0));
		assertEquals(0, FishScale.pay(-3, 5), "nobody pays for selling");
	}

	@Test void aRodThatFishesByItselfFillsTheIceAndNoMore() {
		int iced = 0;
		for (int i = 0; i < 340; i++) iced += FishScale.iced(iced, 1);
		assertEquals(FishScale.ICE, iced);
		assertEquals(FishScale.ICE, FishScale.iced(0, 1000));
		assertEquals(4, FishScale.iced(FishScale.ICE - 4, 10), "the rest of a catch is not fresh");
		assertEquals(3, FishScale.iced(5, 3));
		assertEquals(0, FishScale.iced(FishScale.ICE, 1));
		assertEquals(0, FishScale.iced(FishScale.ICE + 9, 1));
		assertEquals(0, FishScale.iced(3, 0));
		assertEquals(0, FishScale.iced(3, -2));
	}

	@Test void weights() {
		Random r = new Random(3);
		int big = 0;
		for (String k : new String[] {"cod", "salmon", "tropical_fish", "pufferfish"}) {
			assertTrue(FishScale.fish(k));
			assertTrue(FishScale.grams(k, 0) > 0 && FishScale.grams(k, 0) < FishScale.grams(k, .5) && FishScale.grams(k, .5) < FishScale.grams(k, 1));
		}
		for (int i = 0; i < 1000; i++) if (FishScale.grams("cod", r.nextDouble()) > 9000) big++;
		assertTrue(big > 20 && big < 300, "a big one is something special: " + big);
		assertFalse(FishScale.fish("nautilus_shell"));
		assertEquals("80 g", FishScale.weight(80));
		assertEquals("3.2 kg", FishScale.weight(3299));
		assertEquals("14.0 kg", FishScale.weight(14_000));
	}
}
