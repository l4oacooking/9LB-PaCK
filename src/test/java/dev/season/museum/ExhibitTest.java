package dev.season.museum;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ExhibitTest {
	private static Set<String> fields(String type) throws Exception {
		return Arrays.stream(Class.forName(type, false, ExhibitTest.class.getClassLoader()).getDeclaredFields()).map(f -> f.getName().toLowerCase(java.util.Locale.ROOT)).collect(Collectors.toSet());
	}

	@Test void aboutTwoHundredAndFifty() {
		int n = Exhibit.all().size();
		assertTrue(n >= 240 && n <= 300, n + " things");
		assertTrue(Arrays.stream(Wing.values()).allMatch(w -> w.things.size() >= 10), "no empty rooms");
	}

	@Test void payIsFromTwentyToTwoThousand() {
		for (Exhibit e : Exhibit.all()) assertTrue(e.pay() >= 20 && e.pay() <= 2000, e.id());
		assertEquals(20, Exhibit.of("minecraft:coal").pay());
		assertEquals(2000, Exhibit.of("minecraft:nether_star").pay());
		assertTrue(Exhibit.all().stream().filter(e -> e.pay() == 2000).count() <= 4, "only a few are the rarest");
	}

	/** The last milestone must be possible without everything that only one player can get. */
	@Test void theMilestonesCanBeReached() {
		long easy = Exhibit.all().stream().filter(e -> e.pay() <= 200).count();
		assertTrue(easy > Ledger.MILESTONES.getLast().count(), easy + " things that everybody can find");
	}

	@Test void allOfMinecraftsThingsExist() throws Exception {
		Set<String> items = fields("net.minecraft.world.item.Items"), horns = fields("net.minecraft.world.item.Instruments");
		List<String> wrong = Exhibit.all().stream().filter(e -> e.item().startsWith("minecraft:") && !items.contains(e.item().substring(10))).map(Exhibit::id).toList();
		assertEquals(List.of(), wrong);
		for (Wing w : Wing.values()) assertTrue(items.contains(w.icon), w.icon);
		for (Exhibit e : Exhibit.all()) if (!e.variant().isEmpty()) assertTrue(horns.contains(e.variant()), e.id());
	}

	@Test void variants() {
		Exhibit horn = Exhibit.of("minecraft:goat_horn/sing_goat_horn"), coal = Exhibit.of("minecraft:coal");
		assertEquals("minecraft:goat_horn", horn.item());
		assertEquals("sing_goat_horn", horn.variant());
		assertEquals("minecraft:coal", coal.item());
		assertEquals("", coal.variant());
		assertNull(Exhibit.of("minecraft:goat_horn"), "a horn without a sound is none of them");
		assertNull(Exhibit.of("minecraft:dirt"));
	}

	@Test void ranks() {
		assertEquals(Exhibit.Rank.COMMON, Exhibit.of("minecraft:coal").rank());
		assertEquals(Exhibit.Rank.UNCOMMON, Exhibit.of("minecraft:obsidian").rank());
		assertEquals(Exhibit.Rank.RARE, Exhibit.of("minecraft:diamond").rank());
		assertEquals(Exhibit.Rank.VERY_RARE, Exhibit.of("minecraft:echo_shard").rank());
		assertEquals(Exhibit.Rank.LEGEND, Exhibit.of("minecraft:dragon_egg").rank());
	}

	@Test void aWingCountsItsOwn() {
		assertEquals(2, Wing.ORES.count(Set.of("minecraft:coal", "minecraft:diamond", "minecraft:cake")));
		assertEquals(1, Wing.FOOD.count(Set.of("minecraft:coal", "minecraft:diamond", "minecraft:cake")));
		assertEquals(0, Wing.DISCS.count(Set.of()));
	}
}
