package dev.season.games;

import dev.season.games.RaceThings.Need;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/**
 * Looks closely at the land of a match, block by block, for what the bingo card wants to ask for. All of it is made before anybody comes in, so nothing has to be guessed.
 * Iron, redstone, gold and diamonds are below every land and are not counted.
 */
public final class Land {
	/** @param least so many blocks have to be there, enough for everybody @param from height; what is below is there, but nobody would find it */
	private record Plenty(int least, int from, Predicate<BlockState> what) {}
	private static final Map<Need, Plenty[]> BLOCKS = new EnumMap<>(Need.class);
	static {
		BLOCKS.put(Need.SAND, all(new Plenty(24, 50, is(Blocks.SAND, Blocks.RED_SAND))));
		BLOCKS.put(Need.CANE, all(new Plenty(24, 50, is(Blocks.SUGAR_CANE))));
		BLOCKS.put(Need.PUMPKINS, all(new Plenty(3, 50, is(Blocks.PUMPKIN))));
		BLOCKS.put(Need.MUSHROOMS, all(new Plenty(6, 55, is(Blocks.BROWN_MUSHROOM)), new Plenty(4, 55, is(Blocks.RED_MUSHROOM)), new Plenty(10, 55, s -> s.is(BlockTags.SMALL_FLOWERS))));
		BLOCKS.put(Need.KELP, all(new Plenty(60, 30, is(Blocks.KELP, Blocks.KELP_PLANT))));
		BLOCKS.put(Need.CLAY, all(new Plenty(40, 45, is(Blocks.CLAY))));
		// One leaf in 200 drops an apple.
		BLOCKS.put(Need.APPLES, all(new Plenty(4000, 55, is(Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES))));
		BLOCKS.put(Need.WHEAT, all(new Plenty(200, 55, is(Blocks.SHORT_GRASS))));
		// In mountains they are everywhere, also at the outside. Anywhere else there are none.
		BLOCKS.put(Need.EMERALDS, all(new Plenty(120, 40, s -> s.is(BlockTags.EMERALD_ORES))));
	}
	private static final Map<Need, EntityType<?>> ANIMALS = Map.of(Need.COWS, EntityType.COW, Need.SHEEP, EntityType.SHEEP, Need.CHICKENS, EntityType.CHICKEN);
	private static final int HERD = 6;

	private Land() {}

	private static Plenty[] all(Plenty... p) { return p; }
	private static Predicate<BlockState> is(Block... any) { return s -> { for (Block b : any) if (s.is(b)) return true; return false; }; }

	/** What is there for the item race, and everything that only bingo asks for. */
	public static EnumSet<Need> survey(ServerLevel level, BlockPos c, int r) {
		EnumSet<Need> out = ItemRace.survey(level, c, r);
		// The race goes by the kind of land. Here it is counted.
		out.remove(Need.SAND);
		Map<Plenty, int[]> count = new HashMap<>();
		BLOCKS.values().forEach(all -> { for (Plenty p : all) count.put(p, new int[1]); });
		int water = 0, places = 0;
		// Only chunks that are inside the border as a whole.
		for (int x = c.getX() - r + 15 >> 4; x < c.getX() + r >> 4; x++) for (int z = c.getZ() - r + 15 >> 4; z < c.getZ() + r >> 4; z++) {
			places++;
			var biome = level.getUncachedNoiseBiome((x << 4) + 8 >> 2, 60 >> 2, (z << 4) + 8 >> 2);
			if (biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN)) water++;
			LevelChunk chunk = level.getChunk(x, z);
			for (int i = 0; i < chunk.getSections().length; i++) if (!chunk.getSections()[i].hasOnlyAir()) count(chunk.getSections()[i], level.getSectionYFromSectionIndex(i) << 4, count);
		}
		BLOCKS.forEach((need, all) -> { for (Plenty p : all) if (count.get(p)[0] < p.least) return; out.add(need); });
		// Fish and squids come by themselves where it is a river or a sea.
		if (water * 20 > places) out.add(Need.FISH);
		AABB box = new AABB(c.getX() - r, level.getMinY(), c.getZ() - r, c.getX() + r, level.getMaxY(), c.getZ() + r);
		ANIMALS.forEach((need, type) -> { if (level.getEntities(type, box, e -> true).size() >= HERD) out.add(need); });
		GameRules rules = level.getGameRules();
		if (level.getDifficulty() != Difficulty.PEACEFUL && rules.get(GameRules.SPAWN_MOBS) && rules.get(GameRules.SPAWN_MONSTERS)) out.add(Need.MONSTERS);
		return out;
	}

	/** A section knows which blocks it has without looking at each of them, and what there is enough of is not counted any more: so only a few are gone through. */
	private static void count(LevelChunkSection section, int y0, Map<Plenty, int[]> count) {
		for (var e : count.entrySet()) {
			Plenty p = e.getKey();
			int[] n = e.getValue();
			if (n[0] >= p.least || y0 + 15 < p.from || !section.maybeHas(p.what)) continue;
			for (int y = Math.max(0, p.from - y0); y < 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (p.what.test(section.getBlockState(x, y, z))) n[0]++;
		}
	}
}
