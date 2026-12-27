package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LinesTest {
	@Test void everyLineFitsTheBubble() {
		for (Lines.When w : Lines.When.values()) {
			assertTrue(Lines.of(w).length > 0, w.name());
			for (String s : Lines.of(w)) {
				assertTrue(s.replace("%s", "Sixteen_Letters_").length() <= Lines.LONGEST + 14, w + " is too long: " + s);
				assertFalse(s.replace("%s", "").contains("%"), s);
			}
			assertTrue(Lines.say(w, new Random(1), "A".repeat(200)).length() <= Lines.LONGEST);
		}
	}

	@Test void namesAreNotTakenTwiceAndNeverRunOut() {
		Set<String> taken = new HashSet<>();
		Random r = new Random(4);
		for (int i = 0; i < 100; i++) assertTrue(taken.add(Lines.name(r, taken)));
	}

	/** The name decides who has a beard. */
	@Test void everyNameIsAManOrAWoman() {
		Set<String> taken = new HashSet<>();
		Random r = new Random(9);
		int women = 0;
		for (int i = 0; i < 82; i++) { String n = Lines.name(r, taken); taken.add(n); if (Lines.woman(n)) women++; }
		assertEquals(39, women);
		assertTrue(Lines.woman("Hilda") && !Lines.woman("Otto") && !Lines.woman(Lines.name(r, taken)));
	}

	@Test void onlyNormalThings() {
		Set<String> ids = new HashSet<>();
		for (Goods g : Goods.ALL) {
			assertTrue(ids.add(g.id()), "twice: " + g.id());
			assertTrue(g.worth() > 0 && g.seconds() > 0, g.id());
			for (String bad : List.of("diamond", "emerald", "gold", "iron", "netherite", "lapis", "redstone", "debris", "skull", "star", "pearl", "elytra", "shard", "totem", "copper", "quartz", "amethyst"))
				assertFalse(g.id().contains(bad), g.id() + " is treasure");
		}
		for (Goods.Group g : Goods.Group.values()) assertTrue(Goods.ALL.stream().anyMatch(x -> x.group() == g), g.name());
		assertTrue(Goods.ALL.size() > 60);
	}
}
