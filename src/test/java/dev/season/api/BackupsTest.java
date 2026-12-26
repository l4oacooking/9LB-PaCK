package dev.season.api;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupsTest {
	private static List<String> names(Path in) throws IOException { try (Stream<Path> all = Files.list(in)) { return all.map(f -> f.getFileName().toString()).sorted().toList(); } }

	@Test void copiesTheMoneyAndThePackedStagesAndNothingOfOthers(@TempDir Path world) throws IOException {
		Path data = Files.createDirectories(world.resolve("data")), stages = Files.createDirectories(world.resolve("season_concerts"));
		Files.writeString(data.resolve("season_money.dat"), "money");
		Files.writeString(data.resolve("raids.dat"), "not ours");
		Files.writeString(stages.resolve("a.nbt"), "a stage");
		Backups.copy(data);
		Path copies = data.resolve("season_backup"), copy = copies.resolve(names(copies).getFirst());
		assertEquals(List.of("season_concerts", "season_money.dat"), names(copy));
		assertEquals("a stage", Files.readString(copy.resolve("season_concerts/a.nbt")));
	}

	@Test void keepsTheTwelveNewestAndNeverTheBrokenOnes(@TempDir Path world) throws IOException {
		Path data = Files.createDirectories(world.resolve("data")), copies = data.resolve("season_backup");
		Files.writeString(data.resolve("season_money.dat"), "money");
		for (int day = 10; day < 24; day++) Files.writeString(Files.createDirectories(copies.resolve("2020-01-" + day + "_00-00-00/season_concerts")).resolve("a.nbt"), "old");
		Files.writeString(Files.createDirectories(copies.resolve("broken")).resolve("season_money.dat"), "kept aside");
		Backups.copy(data);
		List<String> left = names(copies);
		assertEquals(13, left.size(), "twelve and the folder with the broken ones: " + left);
		assertEquals("2020-01-13_00-00-00", left.getFirst());
		assertTrue(left.contains("broken"));
	}
}
