package dev.season.bank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;

/** Pieces of one thing sold to the bank at about the same time. */
public record Lot(long at, long pieces) {
	public static final Codec<Lot> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Lot::at), Codec.LONG.fieldOf("pieces").forGetter(Lot::pieces)).apply(i, Lot::new));
	/** Kept twice as long as they count, so the price of the last 5 game days can be drawn. */
	static final long KEPT = (long) (2 * Curve.GONE_DAYS * Clock.DAY);
	private static final double STEPS = 1024;

	/** How many pieces weigh on the price at a time. In steps of 1/1024, so adding a number of whole pieces is exact and splitting a sale changes nothing. */
	public static double sold(List<Lot> lots, long time) {
		long full = 0;
		double fading = 0;
		for (Lot l : lots) {
			if (l.at > time) continue;
			double w = Curve.weight((double) (time - l.at) / Clock.DAY);
			if (w == 1) full += l.pieces; else fading += w * l.pieces;
		}
		return full + Math.round(fading * STEPS) / STEPS;
	}

	/** With a new sale. Sales within the same minute are put together, and what is too old even for the drawing is dropped. */
	public static List<Lot> add(List<Lot> lots, long now, long pieces) {
		List<Lot> out = new ArrayList<>(lots);
		out.removeIf(l -> now - l.at > KEPT);
		Lot last = out.isEmpty() ? null : out.getLast();
		if (last != null && last.at / Clock.MINUTE == now / Clock.MINUTE) out.set(out.size() - 1, new Lot(last.at, last.pieces + pieces)); else out.add(new Lot(now, pieces));
		return List.copyOf(out);
	}

	/** Ticks until nothing of this counts any more. */
	public static long gone(List<Lot> lots, long now) {
		long last = lots.stream().mapToLong(Lot::at).max().orElse(Long.MIN_VALUE / 2);
		return Math.max(0, last + (long) (Curve.GONE_DAYS * Clock.DAY) - now);
	}
}
