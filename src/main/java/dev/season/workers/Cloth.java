package dev.season.workers;

import java.util.Locale;
import java.util.UUID;

/** The colour of their shalwar kameez, so that people can be told apart. Grey-blue is the usual one and counts twice. The pictures come from tools/art/workers.cjs, where the names are the same. */
public enum Cloth {
	GREY_BLUE, SAND, OLIVE, BROWN, DARK_BLUE, WHITE;

	public String look() { return name().toLowerCase(Locale.ROOT); }
	/** Always the same for the same person. It uses other digits of the id than {@link Face}, or every beard would wear the same colours. */
	public static Cloth of(UUID id) { return of((id.hashCode() >>> 4) % (values().length + 1) - 1); }
	public static Cloth of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
}
