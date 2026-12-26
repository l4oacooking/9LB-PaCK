package dev.season.events;

import java.util.Map;

/** What somebody died of, as the newspaper sees it. */
enum Cause {
	LAVA("lava"), FIRE("fire"), FALL("fall"), WALL("fall"), DROWN("water"), HUNGER("grave"), CACTUS("cactus"), BERRIES("cactus"), SUFFOCATE("cave"), VOID("void"), LIGHTNING("storm"), CRUSHED("cave"), FROZEN("snow"), BLAST("blast"),
	BED("blast"), CREEPER("creeper"), ZOMBIE("night"), SKELETON("night"), SPIDER("night"), ENDERMAN("night"), WITCH("night"), BLAZE("nether"), GHAST("nether"), PIGLIN("nether"), SLIME("night"), PHANTOM("night"), SILVERFISH("cave"), GUARDIAN("water"),
	WARDEN("cave"), WITHER("wither"), DRAGON("dragon"), GOLEM("village"), BEE("village"), WOLF("village"), LLAMA("village"), GOAT("fall"), PILLAGER("village"), PLAYER("swords"), MAGIC("grave"), OTHER("grave");

	/** The engraving that goes with it. */
	final String art;

	Cause(String art) { this.art = art; }

	/** Who did it, by the name of the kind of creature. */
	private static final Map<String, Cause> WHO = Map.ofEntries(Map.entry("creeper", CREEPER), Map.entry("zombie", ZOMBIE), Map.entry("husk", ZOMBIE), Map.entry("drowned", ZOMBIE), Map.entry("zombie_villager", ZOMBIE),
		Map.entry("zombified_piglin", PIGLIN), Map.entry("skeleton", SKELETON), Map.entry("stray", SKELETON), Map.entry("bogged", SKELETON), Map.entry("parched", SKELETON), Map.entry("wither_skeleton", SKELETON), Map.entry("spider", SPIDER),
		Map.entry("cave_spider", SPIDER), Map.entry("enderman", ENDERMAN), Map.entry("endermite", SILVERFISH), Map.entry("witch", WITCH), Map.entry("blaze", BLAZE), Map.entry("ghast", GHAST), Map.entry("piglin", PIGLIN), Map.entry("piglin_brute", PIGLIN),
		Map.entry("hoglin", PIGLIN), Map.entry("zoglin", PIGLIN), Map.entry("slime", SLIME), Map.entry("magma_cube", SLIME), Map.entry("phantom", PHANTOM), Map.entry("silverfish", SILVERFISH), Map.entry("guardian", GUARDIAN),
		Map.entry("elder_guardian", GUARDIAN), Map.entry("warden", WARDEN), Map.entry("wither", WITHER), Map.entry("ender_dragon", DRAGON), Map.entry("iron_golem", GOLEM), Map.entry("bee", BEE), Map.entry("wolf", WOLF), Map.entry("llama", LLAMA),
		Map.entry("trader_llama", LLAMA), Map.entry("goat", GOAT), Map.entry("pillager", PILLAGER), Map.entry("vindicator", PILLAGER), Map.entry("evoker", PILLAGER), Map.entry("vex", PILLAGER), Map.entry("ravager", PILLAGER), Map.entry("player", PLAYER));

	/** What it was, by the name of the damage. */
	private static final Map<String, Cause> WHAT = Map.ofEntries(Map.entry("lava", LAVA), Map.entry("inFire", FIRE), Map.entry("onFire", FIRE), Map.entry("hotFloor", FIRE), Map.entry("fall", FALL), Map.entry("stalagmite", FALL),
		Map.entry("flyIntoWall", WALL), Map.entry("drown", DROWN), Map.entry("starve", HUNGER), Map.entry("cactus", CACTUS), Map.entry("sweetBerryBush", BERRIES), Map.entry("inWall", SUFFOCATE), Map.entry("cramming", SUFFOCATE), Map.entry("outOfWorld", VOID),
		Map.entry("outsideBorder", VOID), Map.entry("lightningBolt", LIGHTNING), Map.entry("anvil", CRUSHED), Map.entry("fallingBlock", CRUSHED), Map.entry("fallingStalactite", CRUSHED), Map.entry("freeze", FROZEN), Map.entry("explosion", BLAST),
		Map.entry("explosion.player", BLAST), Map.entry("fireworks", BLAST), Map.entry("badRespawnPoint", BED), Map.entry("dragonBreath", DRAGON), Map.entry("wither", MAGIC), Map.entry("witherSkull", WITHER), Map.entry("sonic_boom", WARDEN),
		Map.entry("magic", MAGIC), Map.entry("indirectMagic", MAGIC), Map.entry("thorns", MAGIC), Map.entry("sting", BEE));

	/** @param damage the name of the damage, like "lava" @param attacker the kind of creature behind it, like "zombie", empty if none */
	static Cause of(String damage, String attacker) {
		// Falling, lava and beds are the better story, whoever helped.
		Cause what = WHAT.get(damage), who = WHO.get(attacker);
		if (what == LAVA || what == FALL || what == BED || what == VOID || who == null) return what == null ? OTHER : what;
		return who;
	}

	String key() { return name().toLowerCase(java.util.Locale.ROOT); }
}
