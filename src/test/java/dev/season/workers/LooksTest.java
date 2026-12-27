package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Who looks how, and that there is a picture for everybody. */
class LooksTest {
	private static UUID id(Random r) { return new UUID(r.nextLong(), r.nextLong()); }

	@Test void theSamePersonAlwaysLooksTheSame() {
		Random r = new Random(3);
		for (int i = 0; i < 200; i++) {
			UUID id = id(r), same = UUID.fromString(id.toString());
			assertEquals(Face.of(id, "Otto"), Face.of(same, "Otto"));
			assertEquals(Cloth.of(id), Cloth.of(same));
			assertEquals(Face.WOMAN, Face.of(id, "Hilda"));
			assertNotEquals(Face.WOMAN, Face.of(id, "Otto"));
		}
	}

	@Test void everyColourIsWornAndGreyBlueMostOften() {
		Random r = new Random(5);
		Map<Cloth, Integer> men = new EnumMap<>(Cloth.class), young = new EnumMap<>(Cloth.class);
		for (int i = 0; i < 7000; i++) { UUID id = id(r); (Face.of(id, "Otto") == Face.BEARD ? men : young).merge(Cloth.of(id), 1, Integer::sum); }
		for (Map<Cloth, Integer> m : List.of(men, young)) {
			assertEquals(Cloth.values().length, m.size(), "every colour with every face");
			for (Cloth c : Cloth.values()) assertTrue(c == Cloth.GREY_BLUE ? m.get(c) > 800 : m.get(c) > 350 && m.get(c) < 700, c + ": " + m);
		}
	}

	@Test void nonsenseFromTheNetworkIsSomebodyToo() {
		for (int i : new int[] { -5, 0, 2, 99, Integer.MAX_VALUE, Integer.MIN_VALUE }) { assertNotNull(Face.of(i)); assertNotNull(Cloth.of(i)); }
	}

	/** A missing picture would be a purple and black person. */
	@Test void thereIsAPictureForEverybody() {
		Set<String> all = new HashSet<>();
		for (Trade t : Trade.values()) for (Mood m : Mood.values()) for (Face f : Face.values()) all.add(t.look() + "_" + m.look() + f.ending);
		for (Cloth c : Cloth.values()) { all.add("clothes_" + c.look()); all.add("clothes_" + c.look() + "_rolled"); }
		assertEquals(6 * 4 * 3 + 12, all.size());
		for (String n : all) assertNotNull(LooksTest.class.getResource("/assets/season/textures/entity/workers/" + n + ".png"), n);
	}
}
