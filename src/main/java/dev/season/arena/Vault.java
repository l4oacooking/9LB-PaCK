package dev.season.arena;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

/**
 * Keeps everything a player is and has while they are in a tournament, and gives it back exactly once. It knows nothing about Minecraft, so every crash can be tried in a unit test.
 * <pre>
 * at home --take--> written to disk and read back --> held --> gets the look for inside
 * held --giveBack--> everything as before + the number of the kept thing, both saved in the same file --> the kept file is put away --> at home
 * </pre>
 * The number is what makes it once: it is saved together with the player's things. As long as a file is there whose number the player does not carry, they have not got it back; as soon as they carry it, they have.
 * So a crash between any two steps leads to one of those two states, never to nothing and never to twice.
 *
 * @param <S> everything a player is and has; must have {@code equals}
 */
public final class Vault<S> {
	/** @param number different for every tournament and player, never 0 */
	public record Kept<S>(long number, S all) {}

	/** Where it is kept. Every call is done completely when it returns, or throws. */
	public interface Disk<S> {
		/** Replaces what is there for this player in one step. */
		void write(UUID who, Kept<S> kept) throws IOException;
		/** What is there, or null. */
		Kept<S> read(UUID who) throws IOException;
		/** It was given back: puts the file away. */
		void done(UUID who, long number) throws IOException;
		Collection<UUID> all() throws IOException;
	}

	/** A player, as far as this class is concerned. */
	public interface Person<S> {
		UUID id();
		/** A copy of everything they are and have. */
		S everything();
		/** Replaces everything they are and have. Must not change what it is given. */
		void become(S all);
		/** The number of what they got back last. Part of the same file as their things. */
		long last();
		void last(long number);
		/** Writes them and {@link #last} to disk, for certain. */
		void save() throws IOException;
	}

	private final Disk<S> disk;
	private final LongSupplier numbers;
	private final BiConsumer<String, Exception> trouble;
	private final Map<UUID, Kept<S>> held = new HashMap<>();
	/** Given back, but the file could not be put away yet. */
	private final Map<UUID, Long> leftover = new HashMap<>();

	public Vault(Disk<S> disk, LongSupplier numbers, BiConsumer<String, Exception> trouble) { this.disk = disk; this.numbers = numbers; this.trouble = trouble; }

	/** Finds what is still kept from before a crash. */
	public void open() {
		Collection<UUID> all;
		try { all = disk.all(); } catch (IOException e) { trouble.accept("Cannot look for things kept from a tournament", e); return; }
		for (UUID who : new HashSet<>(all)) try {
			Kept<S> kept = disk.read(who);
			if (kept != null) held.put(who, kept);
		} catch (IOException e) { trouble.accept("The things kept for " + who + " cannot be read; the file is left where it is", e); }
	}

	/** True while this player's real things are in here, so whatever they carry is only a copy. */
	public boolean holds(UUID who) { return held.containsKey(who); }
	public int size() { return held.size(); }
	/** What is kept for this player, or null. Only to look at. */
	S all(UUID who) { return held.containsKey(who) ? held.get(who).all : null; }

	/**
	 * Keeps everything, then changes the player into what they are inside. If this throws, they are as they were before.
	 * @param inside makes the look for inside out of what they have; must not change what it is given
	 */
	public void take(Person<S> person, UnaryOperator<S> inside) throws IOException {
		UUID who = person.id();
		if (holds(who)) throw new IOException("There are already things kept for " + who);
		// If writing failed now, the old file would still be there, but its number would not be the last one any more: after a crash it would be given out a second time.
		if (leftover.containsKey(who)) tidy();
		if (leftover.containsKey(who)) throw new IOException("The kept file of the last tournament is still in the way for " + who);
		Kept<S> kept = new Kept<>(numbers.getAsLong(), person.everything());
		try {
			disk.write(who, kept);
			if (!kept.equals(disk.read(who))) throw new IOException("What was written for " + who + " reads differently");
		} catch (IOException | RuntimeException e) {
			// They still have everything. Whatever is on the disk now must never be given to them.
			person.last(kept.number);
			putAway(who, kept.number);
			throw e instanceof IOException io ? io : new IOException(e);
		}
		held.put(who, kept);
		try {
			person.become(inside.apply(kept.all));
		} catch (RuntimeException e) {
			giveBack(person);
			throw new IOException("Could not go in", e);
		}
	}

	/** The only way back. False if nothing is kept for them. If it throws, everything is still kept; call it again. */
	public boolean giveBack(Person<S> person) throws IOException {
		UUID who = person.id();
		Kept<S> kept = held.get(who);
		if (kept == null) return false;
		if (person.last() != kept.number) {
			person.become(kept.all);
			person.last(kept.number);
		}
		person.save();
		held.remove(who);
		putAway(who, kept.number);
		return true;
	}

	/** Tries again to put away files that could not be moved, because a virus scanner had them open for example. Harmless in the meantime. */
	public void tidy() { for (Map.Entry<UUID, Long> e : new HashMap<>(leftover).entrySet()) { leftover.remove(e.getKey()); putAway(e.getKey(), e.getValue()); } }

	private void putAway(UUID who, long number) {
		try { disk.done(who, number); } catch (IOException e) { leftover.put(who, number); trouble.accept("Could not put away the kept file of " + who + ", trying again later", e); }
	}
}
