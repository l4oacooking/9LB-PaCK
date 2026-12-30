package dev.season.arena;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** What is different in the {@link Mirror}: what is saved of a real chunk and its creatures, made ready for the copy. Only works on the saved form, never on the real thing. */
final class Twin {
	private static final String REAL = "minecraft:overworld";
	/** Our own blocks that belong to somebody, and what of them stays at home. Without it anybody can break them, and whatever happens to them has nothing to do with the real shop, gate or museum. */
	private static final Map<String, Set<String>> OURS = Map.of("season:market_stall", Set.of("owner"), "season:market_display", Set.of("owner"), "season:museum_stand", Set.of("owner"), "season:museum_treasure", Set.of("owner"),
		"season:missions_plate", Set.of("owner"), "season:ticket_gate", Set.of("owner", "gate", "price", "earned", "guests"));
	/** Fights that belong to the whole world, and pearls, which belong to the player who threw them. */
	private static final Set<String> STAYS = Set.of("minecraft:wither", "minecraft:ender_dragon", "minecraft:ender_pearl", "minecraft:player");
	private static final String BAG = "season:events_money_bag";
	/** Marks that parts of this mod put on creatures of something that is going on: a lent boat, a monster of the blood moon. */
	private static final String MARK = "season_";

	private Twin() {}

	/** Changes a saved chunk. True if somebody who has seen the real one does not know everything about this one. */
	static boolean chunk(CompoundTag chunk) {
		boolean other = false;
		for (Tag t : chunk.getListOrEmpty("block_entities")) if (t instanceof CompoundTag b) other |= block(b);
		// Land that is not finished yet keeps its animals here.
		if (!chunk.getListOrEmpty("entities").isEmpty()) chunk.put("entities", creatures(chunk.getListOrEmpty("entities"), u -> true));
		return other;
	}

	/** Changes what is saved of a block. True if there was something to change. */
	static boolean block(CompoundTag b) {
		boolean other = false;
		for (String key : OURS.getOrDefault(b.getStringOr("id", ""), Set.of())) if (b.contains(key)) { b.remove(key); other = true; }
		return other;
	}

	/** @param first whether this real creature is not in the copy yet; asked once for each */
	static ListTag creatures(ListTag all, Predicate<UUID> first) {
		ListTag out = new ListTag();
		for (Tag t : all) if (t instanceof CompoundTag c) { CompoundTag twin = creature(c, first); if (twin != null) out.add(twin); }
		return out;
	}

	/** The copy of a creature or a thing with everything it has and whoever rides on it, or null if it stays at home. */
	static CompoundTag creature(CompoundTag real, Predicate<UUID> first) {
		String id = real.getStringOr("id", "");
		if (STAYS.contains(id) || !id.startsWith("minecraft:") || real.getCompoundOrEmpty("Item").getStringOr("id", "").equals(BAG)) return null;
		for (Tag t : real.getListOrEmpty("Tags")) if (t.asString().orElse("").startsWith(MARK)) return null;
		UUID who = real.read("UUID", UUIDUtil.CODEC).orElse(null);
		if (who != null && !first.test(who)) return null;
		CompoundTag twin = real.copy();
		if (who != null) twin.store("UUID", UUIDUtil.CODEC, of(who));
		// Held by another creature, which is a copy, too. Whoever is held by a player finds nobody and is free.
		twin.getCompound("leash").ifPresent(l -> l.read("UUID", UUIDUtil.CODEC).ifPresent(u -> l.store("UUID", UUIDUtil.CODEC, of(u))));
		twin.getCompound("Brain").flatMap(b -> b.getCompound("memories")).ifPresent(m -> { for (String key : m.keySet()) here(m.getCompoundOrEmpty(key).getCompoundOrEmpty("value")); });
		if (twin.contains("Passengers")) twin.put("Passengers", creatures(twin.getListOrEmpty("Passengers"), first));
		return twin;
	}

	/** A villager looks for their bed and their work in the world they are in. */
	private static void here(CompoundTag place) { if (place.getStringOr("dimension", "").equals(REAL)) place.putString("dimension", Mirror.KEY.identifier().toString()); }

	/** Always the same one for the same creature, and never one of a real creature. */
	static UUID of(UUID real) { return new UUID(real.getMostSignificantBits() ^ 0x5EA5_0A2E_0000_0001L, real.getLeastSignificantBits() ^ 0x0000_3177_0C0F_1ED1L); }
}
