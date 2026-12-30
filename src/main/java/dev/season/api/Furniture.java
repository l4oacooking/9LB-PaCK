package dev.season.api;

import java.util.Set;

/**
 * The mods in our pack that only bring furniture and other things for a house, by the first half of their ids. They have no shop, no way to travel and no power of their own, so their blocks count like Minecraft's: they need a licence to be sold, and whoever may build may build with them.
 * Other mods stay "nobody's business". Whoever adds one to the pack looks at what it can do first, then writes it here.
 */
public final class Furniture {
	public static final Set<String> MODS = Set.of("mcwfurnitures", "mcwlights", "mcwwindows", "beautify");

	private Furniture() {}

	/** @param mod the part of an id before the colon */
	public static boolean is(String mod) { return MODS.contains(mod); }
}
