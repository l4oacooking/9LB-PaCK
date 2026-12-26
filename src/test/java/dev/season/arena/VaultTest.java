package dev.season.arena;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** Plays the whole way in and out with a crash at every single step, and looks whether everybody still has exactly what they had. */
class VaultTest {
	private static final class Crash extends Error {}

	/** What is on the disk outlives a crash; everything else does not. Every write counts as one step and can fail or crash, before or after it was done. */
	private static final class World {
		final Map<UUID, Vault.Kept<List<String>>> safe = new HashMap<>();
		/** What was put away, in order: must never be given out again. */
		final List<Long> archive = new ArrayList<>();
		final Map<UUID, List<String>> things = new HashMap<>();
		final Map<UUID, Long> marks = new HashMap<>();
		final AtomicLong numbers = new AtomicLong();
		int step, crashBefore = -1, crashAfter = -1, failAt = -1;

		void step(Runnable write) throws IOException {
			int n = step++;
			if (n == crashBefore) throw new Crash();
			if (n == failAt) throw new IOException("disk full");
			write.run();
			if (n == crashAfter) throw new Crash();
		}
	}

	private static class Disk implements Vault.Disk<List<String>> {
		final World w;
		Disk(World w) { this.w = w; }
		@Override public void write(UUID who, Vault.Kept<List<String>> kept) throws IOException { w.step(() -> w.safe.put(who, kept)); }
		@Override public Vault.Kept<List<String>> read(UUID who) { return w.safe.get(who); }
		@Override public void done(UUID who, long number) throws IOException {
			w.step(() -> { Vault.Kept<List<String>> k = w.safe.get(who); if (k != null && k.number() == number) { w.safe.remove(who); w.archive.add(number); } });
		}
		@Override public Collection<UUID> all() { return Set.copyOf(w.safe.keySet()); }
	}

	/** Somebody who is online. What they are is only on the disk after a save. */
	private static final class Person implements Vault.Person<List<String>> {
		final World w;
		final UUID id;
		List<String> has;
		long last;
		int became;
		boolean breaks;

		/** Joins: reads the player file. */
		Person(World w, UUID id) { this.w = w; this.id = id; has = w.things.getOrDefault(id, List.of()); last = w.marks.getOrDefault(id, 0L); }
		@Override public UUID id() { return id; }
		@Override public List<String> everything() { return List.copyOf(has); }
		@Override public void become(List<String> all) { if (breaks) { breaks = false; throw new IllegalStateException("broken item"); } has = List.copyOf(all); became++; }
		@Override public long last() { return last; }
		@Override public void last(long number) { last = number; }
		@Override public void save() throws IOException { w.step(() -> { w.things.put(id, has); w.marks.put(id, last); }); }
	}

	private static final List<String> HOME = List.of("diamond sword", "32 bread", "ender chest: 9 netherite"), COPY = List.of("copy of a sword");
	private static final UUID ANNA = new UUID(1, 1), BEN = new UUID(2, 2);

	private static Vault<List<String>> vault(World w) {
		Vault<List<String>> v = new Vault<>(new Disk(w), w.numbers::incrementAndGet, (what, e) -> {});
		v.open();
		return v;
	}
	private static World home(UUID... who) {
		World w = new World();
		for (UUID u : who) w.things.put(u, HOME);
		return w;
	}

	@Test void insideOnlyCopiesAndHomeEverything() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		assertFalse(v.holds(ANNA));
		v.take(anna, h -> COPY);
		assertTrue(v.holds(ANNA));
		assertEquals(COPY, anna.has);
		anna.has = List.of("loot from inside");
		assertTrue(v.giveBack(anna));
		assertEquals(HOME, anna.has);
		assertEquals(HOME, w.things.get(ANNA));
		assertFalse(v.holds(ANNA));
		assertTrue(w.safe.isEmpty());
	}

	@Test void backExactlyOnce() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		v.take(anna, h -> COPY);
		v.giveBack(anna);
		int became = anna.became;
		anna.has = List.of("spent everything");
		assertFalse(v.giveBack(anna), "a second call does nothing");
		assertEquals(List.of("spent everything"), anna.has);
		assertEquals(became, anna.became);
	}

	@Test void cannotGoInTwice() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		v.take(anna, h -> COPY);
		// The second time they only carry copies; those must never replace the real things.
		assertThrows(IOException.class, () -> v.take(anna, h -> List.of()));
		v.giveBack(anna);
		assertEquals(HOME, anna.has);
	}

	/**
	 * Runs in, some play with an autosave, and out again; the server dies at one step and starts again, the player joins again and everything goes on.
	 * Afterwards the player must have exactly what they had, whichever step it was.
	 */
	@Test void crashAtEveryStep() throws IOException {
		for (boolean after : new boolean[] { false, true }) for (int at = 0; ; at++) {
			World w = home(ANNA);
			if (after) w.crashAfter = at; else w.crashBefore = at;
			boolean crashed = false;
			try {
				Vault<List<String>> v = vault(w);
				Person anna = new Person(w, ANNA);
				v.take(anna, h -> COPY);
				anna.has = List.of("copy of a sword", "gold from inside");
				anna.save();
				v.giveBack(anna);
				anna.save();
			} catch (Crash c) { crashed = true; }
			w.crashAfter = w.crashBefore = -1;
			String where = "crash " + (after ? "after" : "before") + " step " + at;
			// A new start, twice: the second one must not change anything any more.
			for (int again = 0; again < 2; again++) {
				Vault<List<String>> v = vault(w);
				Person anna = new Person(w, ANNA);
				v.giveBack(anna);
				assertEquals(HOME, anna.has, where);
				assertFalse(v.holds(ANNA), where);
				anna.save();
				assertEquals(HOME, w.things.get(ANNA), where);
				assertTrue(w.safe.isEmpty(), where);
			}
			if (!crashed) { assertTrue(at >= 5, "there are at least five steps to crash at"); break; }
		}
	}

	/** They are back, spend something, and the server dies: what they spent must not come back. */
	@Test void whatWasSpentAfterwardsStaysSpent() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		v.take(anna, h -> COPY);
		// Given back and saved, but the server dies before the kept file is put away.
		w.crashBefore = w.step + 1;
		assertThrows(Crash.class, () -> v.giveBack(anna));
		w.crashBefore = -1;
		assertFalse(w.safe.isEmpty());
		// They play on, sell their sword and are saved, before anybody looks at the kept file.
		Person back = new Person(w, ANNA);
		back.has = List.of("32 bread");
		back.save();
		Vault<List<String>> next = vault(w);
		Person again = new Person(w, ANNA);
		next.giveBack(again);
		assertEquals(List.of("32 bread"), again.has);
		assertTrue(w.safe.isEmpty());
	}

	@Test void everyStepMayFail() throws IOException {
		for (int at = 0; at < 8; at++) {
			World w = home(ANNA);
			w.failAt = at;
			Vault<List<String>> v = vault(w);
			Person anna = new Person(w, ANNA);
			boolean in = false;
			try { v.take(anna, h -> COPY); in = true; } catch (IOException e) { assertEquals(HOME, anna.has, "not in, nothing taken, step " + at); assertFalse(v.holds(ANNA)); }
			if (in) try { v.giveBack(anna); } catch (IOException e) {
				assertTrue(v.holds(ANNA), "still kept, step " + at);
				assertTrue(v.giveBack(anna), "the second try works");
			}
			assertEquals(HOME, anna.has, "step " + at);
			w.failAt = -1;
			v.tidy();
			assertTrue(w.safe.isEmpty(), "step " + at);
			anna.save();
			assertEquals(HOME, new Person(w, ANNA).has);
		}
	}

	/** Writing worked but reading back did not, and the bad file cannot even be put away: it must never be given to them. */
	@Test void aBadFileIsNeverGivenOut() throws IOException {
		World w = home(ANNA);
		Disk disk = new Disk(w) {
			@Override public Vault.Kept<List<String>> read(UUID who) { return new Vault.Kept<>(w.safe.get(who).number(), List.of("rubbish")); }
			@Override public void done(UUID who, long number) throws IOException { throw new IOException("locked"); }
		};
		Vault<List<String>> v = new Vault<>(disk, w.numbers::incrementAndGet, (what, e) -> {});
		Person anna = new Person(w, ANNA);
		assertThrows(IOException.class, () -> v.take(anna, h -> COPY));
		assertEquals(HOME, anna.has);
		anna.save();
		Vault<List<String>> next = vault(w);
		Person again = new Person(w, ANNA);
		next.giveBack(again);
		assertEquals(HOME, again.has);
		assertTrue(w.safe.isEmpty());
	}

	/** The file of the last tournament could not be put away, and then writing the next one fails too: the old one must never be given out again. */
	@Test void anOldFileInTheWay() throws IOException {
		for (boolean stuck : new boolean[] { false, true }) {
			World w = home(ANNA);
			boolean[] locked = { false }, full = { false };
			Disk disk = new Disk(w) {
				@Override public void write(UUID who, Vault.Kept<List<String>> kept) throws IOException { if (full[0]) throw new IOException("disk full"); super.write(who, kept); }
				@Override public void done(UUID who, long number) throws IOException { if (locked[0]) throw new IOException("locked"); super.done(who, number); }
			};
			Vault<List<String>> v = new Vault<>(disk, w.numbers::incrementAndGet, (what, e) -> {});
			Person anna = new Person(w, ANNA);
			v.take(anna, h -> COPY);
			locked[0] = true;
			assertTrue(v.giveBack(anna));
			assertFalse(w.safe.isEmpty(), "still lying there");
			anna.has = List.of("32 bread");
			anna.save();
			locked[0] = stuck;
			full[0] = true;
			assertThrows(IOException.class, () -> v.take(anna, h -> COPY));
			assertEquals(List.of("32 bread"), anna.has);
			anna.save();
			// The server dies now.
			Vault<List<String>> next = vault(w);
			Person again = new Person(w, ANNA);
			next.giveBack(again);
			assertEquals(List.of("32 bread"), again.has, "the sword was spent and stays spent");
		}
	}

	@Test void aBrokenEntranceLeadsHome() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		assertThrows(IOException.class, () -> v.take(anna, h -> { throw new IllegalStateException("cannot copy that"); }));
		assertEquals(HOME, anna.has);
		assertFalse(v.holds(ANNA));
		anna.breaks = true;
		assertThrows(IOException.class, () -> v.take(anna, h -> COPY));
		assertEquals(HOME, anna.has);
		assertFalse(v.holds(ANNA));
	}

	@Test void aBrokenReturnKeepsEverything() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		v.take(anna, h -> COPY);
		anna.breaks = true;
		assertThrows(IllegalStateException.class, () -> v.giveBack(anna));
		assertTrue(v.holds(ANNA));
		assertTrue(v.giveBack(anna));
		assertEquals(HOME, anna.has);
	}

	@Test void lostConnectionWaitsForThem() throws IOException {
		World w = home(ANNA, BEN);
		w.things.put(BEN, List.of("fishing rod"));
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA), ben = new Person(w, BEN);
		v.take(anna, h -> COPY);
		v.take(ben, h -> h);
		assertEquals(2, v.size());
		anna.save();
		// Anna is gone, Ben goes home normally; days later she comes back.
		v.giveBack(ben);
		assertEquals(List.of("fishing rod"), ben.has);
		Vault<List<String>> next = vault(w);
		assertTrue(next.holds(ANNA));
		assertFalse(next.holds(BEN));
		Person back = new Person(w, ANNA);
		assertEquals(COPY, back.has);
		assertTrue(next.giveBack(back));
		assertEquals(HOME, back.has);
	}

	@Test void manyTournamentsInARow() throws IOException {
		World w = home(ANNA);
		Vault<List<String>> v = vault(w);
		Person anna = new Person(w, ANNA);
		for (int i = 0; i < 50; i++) {
			List<String> now = List.of("thing " + i);
			anna.has = now;
			v.take(anna, h -> COPY);
			if (i % 7 == 3) { anna.save(); v = vault(w); anna = new Person(w, ANNA); }
			v.giveBack(anna);
			assertEquals(now, anna.has);
		}
		assertEquals(50, w.archive.size());
		assertEquals(50, Set.copyOf(w.archive).size(), "every number is used once");
	}
}
