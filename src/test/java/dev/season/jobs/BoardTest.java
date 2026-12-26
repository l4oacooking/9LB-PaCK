package dev.season.jobs;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.season.api.Clock;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BoardTest {
	private static Board fresh(long seed, boolean nether) { return Board.EMPTY.filled(new Random(seed), nether, k -> 0); }

	/** The usual prices of the bank, by the names of the things. */
	private static final Map<String, Double> BANK = new HashMap<>();
	static {
		JsonObject table = JsonParser.parseReader(new InputStreamReader(BoardTest.class.getResourceAsStream("/data/season/prices.json"))).getAsJsonObject();
		for (JsonElement e : table.asMap().values()) {
			Map<String, JsonElement> pieces = e.getAsJsonObject().getAsJsonObject("pieces").asMap();
			// The price is for the first of them.
			double one = e.getAsJsonObject().get("price").getAsDouble() / pieces.values().iterator().next().getAsDouble();
			pieces.forEach((item, n) -> BANK.put(item, one * n.getAsDouble()));
		}
	}
	/** Of a #tag the thing in the picture, which is as dear as the others. */
	private static double bank(Kind k) { return k.bring() ? java.util.Arrays.stream((k.what().startsWith("#") ? k.icon() : k.what()).split(",")).mapToDouble(s -> BANK.getOrDefault(s, 0.0)).max().orElse(0) : 0; }

	@Test void sixDifferentJobsWellMixed() {
		for (int seed = 0; seed < 500; seed++) {
			Board b = fresh(seed, seed % 2 == 0);
			assertEquals(6, b.jobs().size());
			Set<String> kinds = new HashSet<>();
			for (Board.Job j : b.jobs()) assertTrue(kinds.add(j.kind()), "the same job twice");
			long goods = b.jobs().stream().filter(j -> j.what().bring()).count();
			assertTrue(goods >= 2 && goods <= 4, goods + " are goods");
			for (Board.Job j : b.jobs()) assertTrue(b.jobs().stream().filter(o -> o.what().group().equals(j.what().group())).count() <= 2);
			assertEquals(6, b.jobs().stream().map(Board.Job::id).distinct().count());
		}
	}

	@Test void noNetherJobsBeforeTheNether() {
		boolean later = false;
		for (int seed = 0; seed < 300; seed++) {
			assertTrue(fresh(seed, false).jobs().stream().noneMatch(j -> j.what().nether()));
			later |= fresh(seed, true).jobs().stream().anyMatch(j -> j.what().nether());
		}
		assertTrue(later, "they never come up");
	}

	@Test void aNewOneComesWhenOneIsDoneAndNotTheSame() {
		for (int seed = 0; seed < 300; seed++) {
			Board b = fresh(seed, true);
			Board.Job first = b.jobs().get(2);
			Board after = b.finished(first.id(), 10).after(Board.REST).filled(new Random(seed), true, k -> 0);
			assertEquals(6, after.jobs().size());
			assertNull(after.job(first.id()));
			assertTrue(after.jobs().stream().noneMatch(j -> j.kind().equals(first.kind())));
			assertEquals(b.jobs().stream().filter(j -> j != first).map(Board.Job::id).toList(), after.jobs().subList(0, 5).stream().map(Board.Job::id).toList());
			assertEquals(1, after.done());
		}
	}

	/** Whoever has all the goods in a chest still gets only one new job every 15 minutes. */
	@Test void newJobsTakeTheirTime() {
		Random r = new Random(5);
		Board b = fresh(5, true);
		assertEquals(0, b.soon());
		b = b.finished(b.jobs().get(0).id(), 10).filled(r, true, k -> 0);
		assertEquals(5, b.jobs().size());
		assertEquals(Board.REST, b.soon());
		b = b.after(Board.REST - 100).finished(b.jobs().get(0).id(), 10).filled(r, true, k -> 0);
		assertEquals(4, b.jobs().size(), "now two places are empty");
		assertEquals(100, b.soon(), "a second one does not start the time again");
		b = b.after(100).filled(r, true, k -> 0);
		assertEquals(5, b.jobs().size());
		assertEquals(Board.REST, b.soon());
		b = b.after(Board.REST - 1).filled(r, true, k -> 0);
		assertEquals(5, b.jobs().size());
		b = b.after(1).filled(r, true, k -> 0);
		assertEquals(6, b.jobs().size());
		assertEquals(0, b.soon());
	}

	/** Nobody earns anything with a job that is too old, so another one is there at once. */
	@Test void whoDoesNothingAlwaysHasSixJobs() {
		Random r = new Random(6);
		Board b = fresh(6, true);
		for (int i = 0; i < 500; i++) assertEquals(6, (b = b.after(Clock.MINUTE).filled(r, true, BoardTest::bank)).jobs().size());
		b = b.finished(b.jobs().get(3).id(), 1).after(Board.TIME - 1).filled(r, true, BoardTest::bank);
		assertEquals(6, b.jobs().size());
	}

	/** What the bank jobs of an evening of three hours bring if somebody finishes one of them every so many minutes, or as soon as it is there. */
	private static double evening(int minutes) {
		long sum = 0;
		for (int seed = 0; seed < 300; seed++) {
			Random r = new Random(seed);
			Board b = Board.EMPTY;
			for (int minute = 0; minute < 180; minute++) {
				b = b.after(Clock.MINUTE).filled(r, true, BoardTest::bank);
				while (!b.jobs().isEmpty() && (minutes == 0 || minute % minutes == minutes - 1)) {
					Board.Job j = b.jobs().get(0);
					sum += b.payFor(j, 1);
					b = b.finished(j.id(), 1);
					if (minutes > 0) break;
				}
			}
		}
		return sum / 300.0;
	}

	/** An honest evening brings about $2,400. The jobs are a good part of it, and even a room full of goods and farms for everything else is no gold mine. */
	@Test void anEveningOfJobs() {
		double honest = evening(25), everything = evening(0);
		System.out.printf("bank jobs in an evening: $%.0f with one every 25 minutes, $%.0f for whoever does each of them at once%n", honest, everything);
		assertTrue(honest > 800 && honest < 1600, "" + honest);
		assertTrue(everything < 3600, "" + everything);
	}

	/** Workers sell goods from 1.8 times the bank's price on, and never for less than $20. Whoever hands those in here must not gain by it. */
	@Test void goodsFromWorkersAreNoBusiness() {
		// What one piece costs at the bank's price if a worker brings it, or what it is made of.
		Map<String, Double> made = Map.of("torch", (BANK.get("coal") + .1) / 4, "glass", BANK.get("sand"), "bricks", 4 * BANK.get("clay_ball"), "stone_bricks", BANK.get("stone"), "bread", 3 * BANK.get("wheat"), "poppy", .6);
		for (String s : List.of("sand", "gravel", "clay_ball", "cobblestone", "oak_log", "coal", "apple", "carrot", "potato", "pumpkin", "sugar_cane", "sweet_berries", "kelp", "white_wool", "torch", "glass", "bricks", "stone_bricks", "bread", "poppy")) {
			Kind k = Kinds.get("bring_" + s);
			// The cheapest one that will do is what somebody would buy.
			double one = made.containsKey(s) ? made.get(s) : java.util.Arrays.stream((k.what().startsWith("#") ? k.icon() : k.what()).split(",")).mapToDouble(BANK::get).min().orElseThrow();
			for (int n : k.amounts()) {
				long pay = Board.pay(k, n, bank(k)), costs = Math.max(20, (long) Math.ceil(n * one * 1.8));
				assertTrue(pay < costs + 5, k.text(n) + " pays " + pay + ", a worker wants " + costs);
			}
		}
	}

	@Test void payIsRoundAndAlwaysBetterThanTheBank() {
		Kind sand = Kinds.get("bring_sand");
		assertEquals(110, Board.pay(sand, 128, .5));
		for (Kind k : Kinds.all()) for (int amount : k.amounts()) for (double bank : new double[] { 0, .4, 3, 17.25, 400 }) {
			long pay = Board.pay(k, amount, bank);
			assertTrue(pay >= (k.bring() ? 20 : 50) && pay % 5 == 0, k.id() + " pays " + pay);
			assertTrue(pay + 1e-6 >= amount * k.each(), k.id());
			if (k.bring()) assertTrue(pay >= amount * bank * 1.6, k.id() + " pays less than 1.6 times the bank");
		}
	}

	@Test void ordinaryJobsAreSmall() {
		for (Kind k : Kinds.all()) for (int amount : k.amounts()) {
			long pay = Board.pay(k, amount, 0);
			assertTrue(pay <= 700, k.text(amount) + " pays " + pay);
		}
	}

	@Test void onlyTheFirstOfARealDayPaysDouble() {
		Board b = fresh(1, false);
		Board.Job one = b.jobs().get(0), two = b.jobs().get(1);
		assertEquals(one.pay() * 2, b.payFor(one, 100));
		b = b.finished(one.id(), 100);
		assertEquals(two.pay(), b.payFor(two, 100));
		assertEquals(two.pay(), b.payFor(two, 99), "turning the clock back gives nothing");
		assertEquals(two.pay() * 2, b.payFor(two, 101));
	}

	@Test void countingStopsAtTheGoalAndNeverGoesBack() {
		Board b = new Board(List.of(new Board.Job(4, "boat", 1000, 0, 160, Board.TIME)), 5, -1, 0, -1);
		b = b.counted(4, 99_000);
		assertFalse(b.job(4).reached());
		b = b.counted(4, -50_000);
		assertEquals(99_000, b.job(4).progress());
		b = b.counted(4, Long.MAX_VALUE / 2);
		assertEquals(100_000, b.job(4).progress());
		assertTrue(b.job(4).reached());
	}

	@Test void goodsAreNeverDoneByCounting() {
		Board b = new Board(List.of(new Board.Job(1, "bring_sand", 64, 0, 160, Board.TIME)), 2, -1, 0, -1).counted(1, 1000);
		assertFalse(b.job(1).reached());
	}

	@Test void oldJobsAndUnknownOnesGoAway() {
		Board b = new Board(List.of(new Board.Job(1, "boat", 1000, 5, 160, 100), new Board.Job(2, "dropped_later", 1, 0, 50, 5000), new Board.Job(3, "jump", 200, 0, 100, 101)), 4, -1, 0, -1);
		assertEquals(List.of(new Board.Job(3, "jump", 200, 0, 100, 1)), b.after(100).jobs());
	}

	/** A job of a kind that a newer or older version of the mod does not know may not stop anything. */
	@Test void aBoardWithAnUnknownJobIsFilledUpAgain() {
		Board b = new Board(List.of(new Board.Job(1, "dropped_later", 1, 0, 50, 5000), new Board.Job(2, "bring_sand", 64, 0, 160, 5000)), 3, -1, 4, -1).finished(2, 9).filled(new Random(1), true, k -> 0);
		assertEquals(5, b.jobs().size());
		assertTrue(b.jobs().stream().allMatch(j -> j.what() != null));
		assertEquals(5, b.done());
	}

	@Test void textsReadWell() {
		assertEquals("2 stacks of sand", Kinds.get("bring_sand").text(128));
		assertEquals("1 stack of sand", Kinds.get("bring_sand").text(64));
		assertEquals("20 cooked cod", Kinds.get("bring_cooked_cod").text(20));
		assertEquals("96 clay balls", Kinds.get("bring_clay_ball").text(96));
		assertEquals("Breed 10 cows", Kinds.get("breed_cow").text(10));
		assertEquals("Go 2,000 blocks by boat", Kinds.get("boat").text(2000));
		assertEquals("Harvest 64 ripe crops", Kinds.get("harvest").text(64));
		assertEquals("Stay 5 min in the Nether", Kinds.get("nether_time").text(300));
		for (Kind k : Kinds.all()) for (int a : k.amounts()) assertFalse(k.text(a).contains("%"), k.id());
	}

	@Test void enoughKinds() { assertTrue(Kinds.all().size() >= 40); }
}
