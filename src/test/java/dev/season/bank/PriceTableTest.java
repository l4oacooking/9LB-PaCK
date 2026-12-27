package dev.season.bank;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.season.api.Clock;
import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Holds the price table against Minecraft's own recipes. */
class PriceTableTest {
	/** @param in for each place in the recipe the items that fit */
	private record Recipe(String name, List<List<String>> in, String out, int count) {}

	private static final PriceTable TABLE = PriceTable.load();
	private static final List<Recipe> RECIPES = new ArrayList<>();
	private static final Map<String, JsonObject> TAGS = new HashMap<>();

	private static String plain(String id) { return id.replace("minecraft:", ""); }

	private static List<String> items(JsonElement e) {
		if (e.isJsonArray()) return e.getAsJsonArray().asList().stream().flatMap(x -> items(x).stream()).toList();
		String s = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString();
		return s.startsWith("#") ? TAGS.get(plain(s.substring(1))).getAsJsonArray("values").asList().stream().flatMap(x -> items(x).stream()).toList() : List.of(plain(s));
	}

	@BeforeAll static void read() throws IOException {
		URL one = PriceTableTest.class.getResource("/data/minecraft/recipe/iron_block.json");
		JarFile jar = ((JarURLConnection) one.openConnection()).getJarFile();
		Map<String, JsonObject> recipes = new LinkedHashMap<>();
		for (var e : jar.stream().toList()) {
			boolean recipe = e.getName().startsWith("data/minecraft/recipe/"), tag = e.getName().startsWith("data/minecraft/tags/item/");
			if (!e.getName().endsWith(".json") || !recipe && !tag) continue;
			JsonObject o = JsonParser.parseString(new String(jar.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			if (recipe) recipes.put(e.getName().substring(22, e.getName().length() - 5), o); else TAGS.put(e.getName().substring(25, e.getName().length() - 5), o);
		}
		recipes.forEach((name, o) -> {
			if (!o.has("result")) return;
			List<List<String>> in = new ArrayList<>();
			if (o.has("pattern")) for (JsonElement row : o.getAsJsonArray("pattern")) for (char c : row.getAsString().toCharArray()) { if (c != ' ') in.add(items(o.getAsJsonObject("key").get("" + c))); }
			if (o.has("ingredients")) for (JsonElement i : o.getAsJsonArray("ingredients")) in.add(items(i));
			for (String k : List.of("ingredient", "input", "material", "base", "addition", "template")) if (o.has(k)) in.add(items(o.get(k)));
			JsonElement r = o.get("result");
			RECIPES.add(new Recipe(name, in, items(r).getFirst(), r.isJsonObject() && r.getAsJsonObject().has("count") ? r.getAsJsonObject().get("count").getAsInt() : 1));
		});
	}

	/**
	 * How many pieces of {@code thing} at least went into an item: what it counts if it can be sold, or what its cheapest recipe took.
	 * Things that can only be found hold nothing.
	 */
	private static Map<String, Double> inside(PriceTable table, Thing thing) {
		Map<String, List<Recipe>> making = RECIPES.stream().collect(Collectors.groupingBy(Recipe::out));
		Map<String, Double> in = new HashMap<>();
		// Starting high and going down until nothing changes finds the cheapest way, also around circles like ingot and nugget.
		making.keySet().forEach(i -> in.put(i, 1e9));
		table.things().forEach(t -> t.pieces().keySet().forEach(i -> in.put(i, 0.0)));
		thing.pieces().forEach((i, n) -> in.put(i, (double) n));
		for (boolean change = true; change; ) {
			change = false;
			for (var e : making.entrySet()) {
				if (table.of(e.getKey()) != null) continue;
				double least = e.getValue().stream().mapToDouble(r -> cost(r, in) / r.count).min().getAsDouble();
				if (least < in.get(e.getKey()) - 1e-9) { in.put(e.getKey(), least); change = true; }
			}
		}
		return in;
	}

	private static double cost(Recipe r, Map<String, Double> in) { return r.in.stream().mapToDouble(any -> any.stream().mapToDouble(i -> in.getOrDefault(i, 0.0)).min().orElse(0)).sum(); }

	/** The cheapest way to do it with at least one thing that the bank would have bought, directly or some steps before; endless if there is none. Smelting horse armour from a chest is a find, not a loop. */
	private static double loopCost(Recipe r, Map<String, Double> in, Set<String> from) {
		double all = cost(r, in);
		return r.in.stream().mapToDouble(any -> all - any.stream().mapToDouble(i -> in.getOrDefault(i, 0.0)).min().orElse(0) + any.stream().filter(from::contains).mapToDouble(i -> in.getOrDefault(i, 0.0)).min().orElse(1e9)).min().orElse(1e9);
	}

	/** Whether something the bank buys goes into it, directly or some steps before. */
	private static Set<String> madeFromSold(PriceTable table) {
		Set<String> from = new TreeSet<>();
		table.things().forEach(t -> from.addAll(t.pieces().keySet()));
		for (boolean change = true; change; ) {
			change = false;
			for (Recipe r : RECIPES) if (r.in.stream().anyMatch(any -> any.stream().anyMatch(from::contains))) change |= from.add(r.out);
		}
		return from;
	}

	@Test void theRecipesWereRead() {
		assertTrue(RECIPES.size() > 1300, "only " + RECIPES.size());
		assertTrue(RECIPES.stream().anyMatch(r -> r.name.equals("hay_block") && r.in.size() == 9 && r.out.equals("hay_block")));
		assertEquals(9 * 2, inside(TABLE, TABLE.thing("iron")).get("iron_sword"));
	}

	private static List<String> loops(PriceTable table) {
		Set<String> from = madeFromSold(table);
		List<String> loops = new ArrayList<>();
		for (Thing t : table.things()) {
			Map<String, Double> in = inside(table, t);
			for (Recipe r : RECIPES) {
				Integer out = t.pieces().get(r.out);
				if (out != null && out * r.count > loopCost(r, in, from) + 1e-9) loops.add(r.name + ": " + out * r.count + " pieces of " + t.id() + " out of " + loopCost(r, in, from));
			}
		}
		return loops;
	}

	/** Holds for every price, every day and also while the bank pays double for one thing, because both sides count in pieces of the same stock. */
	@Test void noCraftingMakesMoneyOutOfThingsTheBankBuys() { assertEquals(List.of(), loops(TABLE)); }

	@Test void theCheckFindsLoops() {
		String wheat = "{'wheat': {'kind': 'crops', 'price': 1, 'depth': 9, 'pieces': {'wheat': 1, 'hay_block': %s}}%s}";
		assertEquals(List.of(), loops(table(wheat.formatted(9, ""))));
		assertEquals(1, loops(table(wheat.formatted(10, ""))).size(), "a block worth more than its nine parts");
		assertEquals(1, loops(table(wheat.formatted(9, ", 'bread': {'kind': 'crops', 'price': 1, 'depth': 9, 'pieces': {'bread': 1}}"))).size(), "something crafted with a stock of its own");
		assertEquals(1, loops(table("{'logs': {'kind': 'wood', 'price': 1, 'depth': 9, 'pieces': {'oak_log': 1, 'ladder': 1}}}")).size(), "also some steps apart: 7 sticks are less than a log, but give 3 ladders");
	}

	private static PriceTable table(String json) { return new PriceTable(new java.io.StringReader(json.replace('\'', '"'))); }

	@Test void everyItemExists() throws ClassNotFoundException {
		Set<String> items = Arrays.stream(Class.forName("net.minecraft.world.item.Items", false, getClass().getClassLoader()).getDeclaredFields()).map(f -> f.getName().toLowerCase(java.util.Locale.ROOT)).collect(Collectors.toSet());
		TABLE.things().forEach(t -> t.pieces().keySet().forEach(i -> assertTrue(items.contains(i), i)));
	}

	@Test void craftedThingsAreRefused() {
		for (String s : List.of("golden_carrot", "bread", "glass", "iron_sword", "enchanted_book", "firework_rocket", "oak_planks", "stick", "charcoal", "cooked_beef", "torch", "beacon", "golden_apple", "paper", "sugar", "bricks"))
			assertNull(TABLE.of(s), s);
	}

	@Test void aboutAHundredAndTwentyThingsAndTheFixedOnes() {
		assertTrue(TABLE.things().size() >= 115 && TABLE.things().size() <= 130, "" + TABLE.things().size());
		assertEquals(1000, TABLE.of("wither_skeleton_skull").price());
		assertEquals(5, TABLE.of("wither_skeleton_skull").depth());
		assertEquals(9, TABLE.of("iron_ingot").mainPieces());
		assertEquals(TABLE.of("raw_iron_block"), TABLE.of("iron_nugget"));
		assertEquals(50, TABLE.of("diamond").price(), "the user's price");
		assertTrue(TABLE.of("diamond").price() < TABLE.of("netherite_scrap").price(), "netherite is worth more");
		for (Thing t : TABLE.things()) if (t.rare()) assertTrue(t.price() >= 15, t.id()); else assertTrue(t.price() <= 110, t.id());
	}

	/** What is left of the price for the smallest group after somebody has sold a stack. */
	private static double afterAStack(Thing t) { return Curve.part(64 * t.mainPieces(), t.pieceDepth() * Curve.crowd(1)); }

	/** The user sold one stack of diamonds and the price fell from $20 to $3: "it's very normal to sell stacks of diamonds". */
	@Test void aStackOfDiamondsHardlyMovesThePrice() {
		Thing d = TABLE.of("diamond");
		assertTrue(afterAStack(d) > .9, "" + afterAStack(d));
		assertTrue(Curve.worth(d.piecePrice(), d.pieceDepth() * Curve.crowd(1), 0, 64) > 3000 * Curve.DOLLAR);
		for (String s : List.of("iron_ingot", "gold_ingot", "emerald", "coal", "redstone", "lapis_lazuli", "oak_log", "beef", "leather")) assertTrue(afterAStack(TABLE.of(s)) > .7, s + " " + afterAStack(TABLE.of(s)));
	}

	/** What a group sells in an evening of 3 hours = 9 game days, in three rounds. Returns dollars for each of the 4. */
	private static double evening(Map<String, Integer> each) {
		Map<String, List<Lot>> sold = new HashMap<>();
		long got = 0;
		for (int round = 0; round < 3; round++) for (var e : each.entrySet()) {
			Thing t = TABLE.of(e.getKey());
			long now = round * 3 * Clock.DAY, n = 4L * e.getValue() * t.pieces().get(e.getKey()) / 3;
			List<Lot> lots = sold.getOrDefault(t.id(), List.of());
			got += Curve.worth(t.piecePrice(), t.pieceDepth(), Lot.sold(lots, now), n);
			sold.put(t.id(), Lot.add(lots, now, n));
		}
		return got / (double) Curve.DOLLAR / 4;
	}

	/** What one player brings home from an evening with a bit of everything: caves, trees, a field, some hunting. */
	private static final Map<String, Integer> HONEST = Map.ofEntries(Map.entry("iron_ingot", 130), Map.entry("gold_ingot", 45), Map.entry("coal", 200), Map.entry("diamond", 16), Map.entry("redstone", 130),
		Map.entry("lapis_lazuli", 50), Map.entry("cobblestone", 900), Map.entry("oak_log", 192), Map.entry("spruce_log", 192), Map.entry("wheat", 250), Map.entry("carrot", 200), Map.entry("beef", 60), Map.entry("leather", 24),
		Map.entry("white_wool", 40), Map.entry("sand", 250), Map.entry("bone", 70), Map.entry("gunpowder", 30), Map.entry("ender_pearl", 10), Map.entry("quartz", 150), Map.entry("blaze_rod", 12), Map.entry("sugar_cane", 200),
		Map.entry("copper_ingot", 120), Map.entry("honeycomb", 20), Map.entry("salmon", 25));

	@Test void anHonestEveningBringsAFewThousandDollars() {
		double got = evening(HONEST);
		System.out.printf("an honest evening: $%.0f for each of 4 players%n", got);
		assertTrue(got > 2000 && got < 5000, "" + got);
	}

	@Test void anEndlessFarmOfOneThingNeverBeatsDoingSeveral() {
		double honest = evening(HONEST);
		for (Thing t : TABLE.things()) {
			// No machine makes diamonds: every one is dug by hand.
			if (t.rare() || t.id().equals("diamond")) continue;
			double farm = 0;
			// The best a clever farmer can do: whatever amount per round brings the most.
			for (int n = 16; n < 200_000; n *= 2) farm = Math.max(farm, evening(Map.of(t.main(), n)));
			assertTrue(farm < honest / 3, t.id() + " " + farm);
		}
	}
}
