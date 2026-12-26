package dev.season.bank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Money somebody owes the bank. One fifth more than was borrowed; the first money from sales pays it back. */
public record Loan(long at, long borrowed, long owes) {
	public static final Codec<Loan> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.optionalFieldOf("at", 0L).forGetter(Loan::at), Codec.LONG.fieldOf("borrowed").forGetter(Loan::borrowed),
		Codec.LONG.fieldOf("owes").forGetter(Loan::owes)).apply(i, Loan::new));
	/** Everybody can borrow this much, so a bad start is never the end. */
	public static final long LEAST = 500;

	/** What has to be paid back: 20% more, rounded up to whole dollars. */
	public static long back(long borrowed) { return borrowed + borrowed / 5 + (borrowed % 5 > 0 ? 1 : 0); }
	/** The most somebody can borrow: half of what the bank, its jobs, missions and finds ever paid them. Money from friends does not count. */
	public static long limit(long earned) { return Math.max(LEAST, earned / 2); }

	public static Loan of(long now, long amount) { return new Loan(now, amount, back(amount)); }
	/** How much of some money goes to the bank. */
	public long takes(long money) { return Math.clamp(money, 0, owes); }
	public Loan paid(long money) { return new Loan(at, borrowed, owes - takes(money)); }
	public boolean done() { return owes <= 0; }
	/** From 0 to 1. */
	public double progress() { return borrowed <= 0 ? 1 : 1 - (double) owes / back(borrowed); }
}
