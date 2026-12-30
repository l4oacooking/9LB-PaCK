package dev.season.update;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackTest {
	private static final List<String> FROM = List.of("https://github.com/l4oacooking/9LB-PaCK/releases/download/");
	private static final String URL = FROM.getFirst() + "v1/";
	private static String sum(char c) { return String.valueOf(c).repeat(128); }
	private static Pack.Entry e(String name, String id, char sum, String who) { return new Pack.Entry(name, id, sum(sum), 5, URL + name, who); }
	private static Pack.Have h(String name, String id, char sum) { return new Pack.Have(name, id, sum(sum)); }
	private static Pack pack(List<String> gone, Pack.Entry... files) { return new Pack("0.2.0", "1.21.11", "0.17.3", List.of(), List.of(files), gone, List.of(), List.of()); }
	private static List<String> names(Pack.Plan p) { return p.get().stream().map(Pack.Entry::name).toList(); }

	private static final Pack.Entry SEASON = e("season.jar", "season", 'a', "all"), GROOVE = e("groovebox.jar", "groovebox", 'b', "all"), SODIUM = e("sodium-2.jar", "sodium", 'c', "all"), ZOOM = e("axolotl.jar", "axolotlclient", 'd', "others");

	@Test void replacesOnlyWhatChanged() {
		Pack.Plan p = pack(List.of(), SEASON, GROOVE).plan("0.1.0", true, List.of(h("season.jar", "season", '1'), h("groovebox.jar", "groovebox", 'b')));
		assertEquals(List.of("season.jar"), names(p));
		assertEquals(List.of(), p.out());
	}

	@Test void nothingToDo() { assertTrue(pack(List.of("old.jar"), SEASON).plan("0.2.0", true, List.of(h("season.jar", "season", 'a'))).nothing()); }

	/** The user tries out a version nobody else has yet. */
	@Test void anOwnNewerOneStays() {
		assertTrue(pack(List.of(), SEASON, GROOVE).plan("0.3.0", true, List.of(h("season.jar", "season", '9'))).nothing());
		assertTrue(pack(List.of(), SEASON).plan("0.2.0", true, List.of(h("season.jar", "season", '9'))).nothing());
	}

	/** Lunar may leave out a mod it does not know. */
	@Test void addsWhatIsMissingInTheSameVersion() { assertEquals(List.of("groovebox.jar"), names(pack(List.of(), SEASON, GROOVE).plan("0.2.0", true, List.of(h("season.jar", "season", 'a'))))); }

	/** Saved twice by a browser, or named by hand: two of them would clash. */
	@Test void ourOwnUnderAnotherName() {
		Pack.Plan p = pack(List.of(), SEASON).plan("0.1.0", true, List.of(h("season (1).jar", "season", '1')));
		assertEquals(List.of("season.jar"), names(p));
		assertEquals(List.of("season (1).jar"), p.out());
	}

	@Test void othersModsAreReplacedOnlyIfThePackBroughtThem() {
		Pack p = pack(List.of("sodium-1.jar"), SODIUM);
		assertEquals(List.of("sodium-2.jar"), names(p.plan("0.1.0", true, List.of(h("sodium-1.jar", "sodium", '1')))));
		assertEquals(List.of("sodium-1.jar"), p.plan("0.1.0", true, List.of(h("sodium-1.jar", "sodium", '1'))).out());
		assertTrue(p.plan("0.1.0", true, List.of(h("sodium-mine.jar", "sodium", '7'))).nothing(), "the player's own version stays");
	}

	@Test void whatThePackNoLongerHasGoes() {
		Pack.Plan p = pack(List.of("away.jar", "sodium-2.jar"), SODIUM).plan("0.1.0", true, List.of(h("away.jar", "away", '1'), h("mine.jar", "mine", '2'), h("sodium-2.jar", "sodium", 'c')));
		assertEquals(List.of("away.jar"), p.out(), "not the player's own mods, and not one that is back");
		assertEquals(List.of(), names(p));
	}

	@Test void lunarHasSomeThingsBuiltIn() {
		assertEquals(List.of(), names(pack(List.of(), ZOOM).plan("0.1.0", true, List.of())));
		assertEquals(List.of("axolotl.jar"), names(pack(List.of(), ZOOM).plan("0.1.0", false, List.of())));
	}

	@Test void versions() {
		assertTrue(Pack.compare("0.10.0", "0.9.9") > 0);
		assertTrue(Pack.compare("1.0", "0.9.9") > 0);
		assertEquals(0, Pack.compare("1.0", "1.0.0"));
		assertTrue(Pack.compare("0.1.0", "0.2.0") < 0);
	}

	private static String json(String name, String url, String sum) { return "{\"version\":\"1\",\"minecraft\":\"1.21.11\",\"loader\":\"0.17.3\",\"news\":[\"a\"],\"gone\":[],\"files\":[{\"name\":\"" + name + "\",\"id\":\"x\",\"sha512\":\"" + sum + "\",\"size\":5,\"url\":\"" + url + "\"}]}"; }

	@Test void refusesWhatIsNotOurs() {
		assertEquals("all", Pack.read(json("a.jar", URL + "a.jar", sum('a')), FROM).files().getFirst().who());
		for (String bad : List.of("../a.jar", "a\\\\b.jar", "a/b.jar", "a.exe", ".jar", "C:a.jar")) assertThrows(IllegalArgumentException.class, () -> Pack.read(json(bad, URL + "a.jar", sum('a')), FROM), bad);
		assertThrows(IllegalArgumentException.class, () -> Pack.read(json("a.jar", "https://example.com/a.jar", sum('a')), FROM));
		assertThrows(IllegalArgumentException.class, () -> Pack.read(json("a.jar", "http://github.com/l4oacooking/9LB-PaCK/releases/download/a.jar", sum('a')), FROM));
		assertThrows(IllegalArgumentException.class, () -> Pack.read(json("a.jar", URL + "a.jar", "12"), FROM));
	}

	private static final Pack.Entry LIVELY = e("Lively.zip", "entity_model_features", 'e', "all");
	private static Pack looks(List<String> gone, Pack.Entry... resources) { return new Pack("0.2.0", "1.21.11", "0.17.3", List.of(), List.of(), List.of(), List.of(resources), gone); }

	@Test void aResourcePackComesOnce() {
		Pack p = looks(List.of(), LIVELY);
		assertEquals(List.of("Lively.zip"), names(p.resources("0.1.0", true, List.of(), Set.of())));
		assertEquals(List.of("Lively.zip"), names(p.resources("0.2.0", true, List.of(h("Mine.zip", "", '1')), Set.of())), "games before 0.4.0 bring the mods only, the new one gets the rest at its first start");
		assertTrue(p.resources("0.2.0", true, List.of(h("Lively.zip", "", 'e')), Set.of("Lively.zip")).nothing());
		assertTrue(p.resources("0.2.0", true, List.of(), Set.of("Lively.zip")).nothing(), "the player took it away");
		assertTrue(p.resources("0.1.0", true, List.of(), Set.of("Lively.zip")).nothing(), "also in a newer version");
		assertTrue(p.resources("0.2.0", true, List.of(h("FreshAnimations_v1.zip", "", 'e')), Set.of()).nothing(), "the player had the same one before");
		assertTrue(p.resources("0.3.0", true, List.of(), Set.of()).nothing(), "somebody who builds the mod");
	}

	@Test void aChangedResourcePackIsReplacedByANewVersionOnly() {
		Pack p = looks(List.of("Old.zip", "Lively.zip"), LIVELY);
		List<Pack.Have> have = List.of(h("Lively.zip", "", '1'), h("Old.zip", "", '2'), h("Mine.zip", "", '3'));
		assertEquals(List.of("Lively.zip"), names(p.resources("0.1.0", true, have, Set.of("Lively.zip"))));
		assertEquals(List.of("Old.zip"), p.resources("0.1.0", true, have, Set.of()).out(), "not the player's own, and not one that is back");
		assertTrue(p.resources("0.2.0", true, have, Set.of()).nothing());
	}

	@Test void resourcePacksOnlyForThoseTheyAreMeantFor() {
		Pack p = looks(List.of(), e("Others.zip", "x", 'e', "others"), e("Lunar.zip", "x", 'f', "lunar"));
		assertEquals(List.of("Lunar.zip"), names(p.resources("0.1.0", true, List.of(), Set.of())));
		assertEquals(List.of("Others.zip"), names(p.resources("0.1.0", false, List.of(), Set.of())));
	}

	private static String resource(String name, String url, String sum) { return json("a.jar", URL + "a.jar", sum('a')).replace("\"files\"", "\"resourcepacksGone\":[\"Old one.zip\"],\"resourcepacks\":[{\"name\":\"" + name + "\",\"needs\":\"entity_model_features\",\"sha512\":\"" + sum + "\",\"size\":5,\"url\":\"" + url + "\"}],\"files\""); }

	@Test void readsResourcePacksAndRefusesTheSame() {
		Pack p = Pack.read(resource("Fresh Animations.zip", URL + "a%2B.zip", sum('b')), FROM);
		assertEquals(1, p.files().size());
		assertEquals("Fresh Animations.zip", p.resources().getFirst().name());
		assertEquals("entity_model_features", p.resources().getFirst().id());
		assertEquals(List.of("Old one.zip"), p.resourcesGone());
		assertEquals(List.of(), Pack.read(json("a.jar", URL + "a.jar", sum('a')), FROM).resources(), "lists of older versions have none");
		for (String bad : List.of("../a.zip", "..\\\\a.zip", "a/b.zip", "C:a.zip", "a.jar", ".zip", "a.zip.exe")) assertThrows(IllegalArgumentException.class, () -> Pack.read(resource(bad, URL + "a.zip", sum('b')), FROM), bad);
		assertThrows(IllegalArgumentException.class, () -> Pack.read(resource("a.zip", "https://example.com/a.zip", sum('b')), FROM));
		assertThrows(IllegalArgumentException.class, () -> Pack.read(resource("a.zip", URL + "a.zip", "12"), FROM));
	}

	/** That is how 0.3.0 reads it, too: one resource pack in there, and nobody who has it would ever get an update again. */
	@Test void neverAResourcePackAmongTheMods() { assertThrows(IllegalArgumentException.class, () -> Pack.read(json("a.zip", URL + "a.zip", sum('a')), FROM)); }

	@TempDir Path dir;

	private void file(String at, String text) throws IOException { Path p = dir.resolve(at); Files.createDirectories(p.getParent()); Files.writeString(p, text); }
	private String text(String at) throws IOException { return Files.readString(dir.resolve(at)); }
	private void plan(String... lines) throws IOException { Files.write(dir.resolve("work/plan.txt"), List.of(lines)); }

	private boolean swap() throws IOException { return Swap.run(dir.resolve("mods"), dir.resolve("resourcepacks"), dir.resolve("work"), 0); }
	private String put(String name) throws IOException { return "put\t" + Swap.sum(dir.resolve("work/new").resolve(name)) + "\t" + name; }

	@Test void resourcePacksHaveTheirOwnFolder() throws IOException {
		file("mods/season.jar", "old"); file("work/new/season.jar", "new"); file("resourcepacks/Lively.zip", "1"); file("resourcepacks/Old.zip", "o"); file("resourcepacks/Mine.zip", "mine"); file("work/new/Lively.zip", "2");
		plan(put("season.jar"), put("Lively.zip"), "out\tOld.zip");
		assertTrue(swap());
		assertEquals("new", text("mods/season.jar")); assertEquals("2", text("resourcepacks/Lively.zip")); assertEquals("mine", text("resourcepacks/Mine.zip"));
		assertFalse(Files.exists(dir.resolve("resourcepacks/Old.zip"))); assertFalse(Files.exists(dir.resolve("mods/Lively.zip")));
		assertEquals("1", text("work/old/Lively.zip")); assertEquals("o", text("work/old/Old.zip"));
	}

	/** Mods and resource packs belong together: one that is stuck keeps everything as it was. */
	@Test void allOrNothingWithResourcePacks() throws IOException {
		file("mods/season.jar", "old"); file("work/new/season.jar", "new"); file("resourcepacks/Lively.zip", "1"); file("work/new/Lively.zip", "2"); file("work/old/Lively.zip/full", "x");
		plan(put("season.jar"), put("Lively.zip"));
		assertFalse(swap());
		assertEquals("old", text("mods/season.jar")); assertEquals("1", text("resourcepacks/Lively.zip")); assertEquals("2", text("work/new/Lively.zip"));
		assertTrue(Files.exists(dir.resolve("work/failed.txt")));
	}

	@Test void onlyResourcePacksOfTheSameSizeAreCompared() throws IOException {
		file("resourcepacks/A.zip", "12345"); file("resourcepacks/Big.zip", "1234567"); file("resourcepacks/a.txt", "12345");
		List<Pack.Have> have = looks(List.of(), LIVELY).lookAtResources(dir.resolve("resourcepacks"));
		assertEquals(2, have.size());
		for (Pack.Have h : have) assertEquals(h.name().equals("A.zip") ? Swap.sum(dir.resolve("resourcepacks/A.zip")) : "", h.sha512());
		assertEquals(List.of(), looks(List.of(), LIVELY).lookAtResources(dir.resolve("nowhere")));
	}

	@Test void putsTheNewOnesIn() throws IOException {
		file("mods/season.jar", "old"); file("mods/away.jar", "away"); file("mods/mine.jar", "mine"); file("work/new/season.jar", "new"); file("work/new/more.jar", "more");
		plan("put\t" + Swap.sum(dir.resolve("work/new/season.jar")) + "\tseason.jar", "put\t" + Swap.sum(dir.resolve("work/new/more.jar")) + "\tmore.jar", "out\taway.jar");
		assertTrue(swap());
		assertEquals("new", text("mods/season.jar")); assertEquals("more", text("mods/more.jar")); assertEquals("mine", text("mods/mine.jar"));
		assertFalse(Files.exists(dir.resolve("mods/away.jar")));
		assertEquals("old", text("work/old/season.jar"), "the version before is kept");
		assertFalse(swap(), "only once");
	}

	/** A folder with something in it stands for a file that cannot be replaced. */
	@Test void allOrNothing() throws IOException {
		file("mods/season.jar", "old"); file("mods/b.jar", "b old"); file("work/new/season.jar", "new"); file("work/new/b.jar", "b new"); file("work/old/b.jar/full", "x");
		plan("put\t" + Swap.sum(dir.resolve("work/new/season.jar")) + "\tseason.jar", "put\t" + Swap.sum(dir.resolve("work/new/b.jar")) + "\tb.jar");
		assertFalse(swap());
		assertEquals("old", text("mods/season.jar")); assertEquals("b old", text("mods/b.jar")); assertEquals("new", text("work/new/season.jar"));
		assertTrue(Files.exists(dir.resolve("work/failed.txt")));
	}

	@Test void aDamagedFileIsNotPutIn() throws IOException {
		file("mods/season.jar", "old"); file("work/new/season.jar", "half");
		plan("put\t" + sum('a') + "\tseason.jar");
		assertFalse(swap());
		assertEquals("old", text("mods/season.jar"));
	}

	@Test void readsTheNameOfAMod() throws IOException {
		Path jar = dir.resolve("x.jar");
		try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) { z.putNextEntry(new ZipEntry("fabric.mod.json")); z.write("{\"id\":\"sodium\"}".getBytes()); }
		Files.writeString(dir.resolve("broken.jar"), "no zip");
		assertEquals("sodium", Pack.id(jar));
		assertEquals("", Pack.id(dir.resolve("broken.jar")));
		assertEquals(2, Pack.look(dir).size());
	}
}
