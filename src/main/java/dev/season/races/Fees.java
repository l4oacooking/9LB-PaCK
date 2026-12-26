package dev.season.races;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Who gets what of the entry fees. Nothing is made and nothing is lost: both parts together are always what was paid. */
public final class Fees {
	/** Of every fee that somebody else pays goes this part to whoever built the track. */
	public static final int BUILDER = 20;
	/** More would only be typing mistakes. */
	public static final long MOST = 1_000_000;

	/** @param builder for the builder @param pot for the winner, or for whoever beats the best time next */
	public record Shares(long builder, long pot) {}

	private Fees() {}

	/** The builder pays the fee too, or they could win other people's money for nothing, but gets no part of their own. */
	public static Shares of(Map<UUID, Long> paid, UUID builder) {
		long others = 0, all = 0;
		for (Map.Entry<UUID, Long> e : paid.entrySet()) {
			all += e.getValue();
			if (!e.getKey().equals(builder)) others += e.getValue();
		}
		long part = others * BUILDER / 100;
		return new Shares(part, all - part);
	}

	/** Whose money it is that is left for the pot, to the dollar: together exactly {@link Shares#pot}. So the jackpot knows whom to pay back if the track is torn down. */
	public static Map<UUID, Long> rest(Map<UUID, Long> paid, UUID builder) {
		Map<UUID, Long> rest = new LinkedHashMap<>();
		long others = 0, taken = 0;
		for (Map.Entry<UUID, Long> e : paid.entrySet()) {
			long left = e.getValue();
			if (!e.getKey().equals(builder)) {
				others += e.getValue();
				long part = others * BUILDER / 100 - taken;
				taken += part;
				left -= part;
			}
			if (left > 0) rest.put(e.getKey(), left);
		}
		return rest;
	}
}
