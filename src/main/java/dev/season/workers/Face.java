package dev.season.workers;

import java.util.UUID;

/** Every trade has three looks, so two of the same trade are not twins. The pictures come from tools/art/workers.cjs, where the endings of the files are the same. */
public enum Face {
	BEARD(""), WOMAN("_b"), YOUNG("_c");

	public final String ending;
	Face(String ending) { this.ending = ending; }

	/** Always the same for the same person, also after a restart. A Hilda has no beard, everything else is decided by the id. */
	public static Face of(UUID id, String name) { return Lines.woman(name) ? WOMAN : (id.hashCode() & 1) == 0 ? BEARD : YOUNG; }
	public static Face of(int i) { return values()[Math.clamp(i, 0, values().length - 1)]; }
}
