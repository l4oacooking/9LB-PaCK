package dev.season.games;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What one player got for monster waves lately. The bonus is new money, so it cannot be earned again and again:
 * within two game days everybody gets as much as their best try is worth, in one go or bit by bit.
 *
 * @param since when the two days began @param paid how much they got since then
 */
public record Bonus(long since, long paid) {
	public static final long WINDOW = 2 * 20 * 60 * 20;
	public static final Codec<Bonus> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("since").forGetter(Bonus::since), Codec.LONG.fieldOf("paid").forGetter(Bonus::paid)).apply(i, Bonus::new));

	private static boolean fresh(Bonus old, long now) { return old == null || now - old.since >= WINDOW || now < old.since; }

	/** What is still to be paid to somebody whose waves are worth {@code worth}. {@code old} may be null. */
	public static long due(Bonus old, long worth, long now) { return Math.max(0, worth - (fresh(old, now) ? 0 : old.paid)); }

	/** What to remember after that. */
	public static Bonus after(Bonus old, long worth, long now) { long due = due(old, worth, now); return fresh(old, now) ? new Bonus(now, due) : new Bonus(old.since, old.paid + due); }
}
