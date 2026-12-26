package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class EngravingsTest {
	@Test void byTheWords() {
		assertEquals("trophy", Engravings.guess("Ann wins the boat race", ""));
		assertEquals("swords", Engravings.guess("Wanted: Ben", "Somebody pays for it."));
		assertEquals("fish", Engravings.guess("Something is in the pond", "It looks like a fish."), "the text counts if the headline says nothing");
		assertEquals("press", Engravings.guess("Hello", "Nothing special."));
	}

	/** Every picture the paper can ask for has been drawn. */
	@Test void allOfThemExist() {
		Path dir = Path.of("src/main/resources/assets/season/textures/gui/events");
		// Tests may run in a folder inside the project.
		for (Path p = Path.of("").toAbsolutePath(); !Files.isDirectory(dir) && p != null; p = p.getParent()) if (Files.isDirectory(p.resolve(dir))) dir = p.resolve(dir);
		assertTrue(Files.isDirectory(dir), "run node tools/make-assets.cjs events");
		List<String> all = new java.util.ArrayList<>(List.of("wither", "dragon", "grave", "bed", "fall", "money", "crash", "cart", "fish", "moon", "table"));
		for (String id : Headlines.firsts()) all.add(Engravings.first(id));
		for (Cause c : Cause.values()) all.add(c.art);
		for (String w : new String[] {"dragon", "wither", "tournament", "bounty", "fish", "bank", "bed ", "treasure", "diamond", "creeper", "moon", "concert", "nothing"}) all.add(Engravings.guess(w, ""));
		for (String art : all) assertTrue(Files.exists(dir.resolve("art_" + art + ".png")), "no picture " + art);
	}
}
