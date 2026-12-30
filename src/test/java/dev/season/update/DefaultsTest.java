package dev.season.update;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefaultsTest {
	@TempDir Path dir;

	private void file(String at, String text) throws IOException { Path p = dir.resolve(at); Files.createDirectories(p.getParent()); Files.writeString(p, text); }
	private String text(String at) throws IOException { return Files.readString(dir.resolve(at)); }

	@Test void aNewPlayerGetsAllOfIt() throws IOException {
		file("from/options.txt", "version:4671\nkey_wheel:key.keyboard.z\n"); file("from/config/emotecraft.json", "{}");
		Files.createDirectories(dir.resolve("game"));
		Defaults.put(dir.resolve("from"), dir.resolve("game"));
		assertEquals("version:4671\nkey_wheel:key.keyboard.z\n", text("game/options.txt"));
		assertEquals("{}", text("game/config/emotecraft.json"));
	}

	/** Those who have the pack already, and everybody in Lunar. */
	@Test void onlyWhatIsNotThereYet() throws IOException {
		file("from/options.txt", "version:4671\nkey_wheel:key.keyboard.z\nkey_other:key.keyboard.x\n"); file("from/config/emotecraft.json", "{}");
		file("game/options.txt", "version:4000\nfov:0.5\nkey_other:key.keyboard.q\nresourcePacks:[\"vanilla\",\"file/a: b.zip\"]\n"); file("game/config/emotecraft.json", "mine");
		Defaults.put(dir.resolve("from"), dir.resolve("game"));
		assertEquals(List.of("version:4000", "fov:0.5", "key_other:key.keyboard.q", "resourcePacks:[\"vanilla\",\"file/a: b.zip\"]", "key_wheel:key.keyboard.z"), Files.readAllLines(dir.resolve("game/options.txt")));
		assertEquals("mine", text("game/config/emotecraft.json"));
	}

	/** The key was changed later: it stays changed at every start. */
	@Test void neverTwice() throws IOException {
		file("from/options.txt", "key_wheel:key.keyboard.z\n"); file("game/options.txt", "key_wheel:key.keyboard.g\n");
		Defaults.put(dir.resolve("from"), dir.resolve("game"));
		assertEquals("key_wheel:key.keyboard.g\n", text("game/options.txt"));
	}
}
