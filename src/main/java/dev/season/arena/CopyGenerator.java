package dev.season.arena;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Makes empty space, except where a copy of the real world was laid out for it. Because the copy comes in while the chunks are made, Minecraft works out heights and light itself
 * and no neighbour block ever notices that something was placed.
 */
final class CopyGenerator extends ChunkGenerator {
	static final MapCodec<CopyGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Biome.CODEC.fieldOf("biome").forGetter(g -> g.biome)).apply(i, i.stable(CopyGenerator::new)));

	/** One chunk of the real world. Never changed after it was made, because the threads that make chunks read it. */
	record Piece(LevelChunkSection[] sections, List<CompoundTag> extras) {}
	static final Map<Long, Piece> PIECES = new ConcurrentHashMap<>();

	/** Never {@link LevelChunkSection#copy}: Lithium does not get to know about a section that was made that way, and the server stops as soon as grass or dirt changes in it. */
	static LevelChunkSection copy(LevelChunkSection s) { return new LevelChunkSection(s.getStates().copy(), s.getBiomes().copy()); }

	private final Holder<Biome> biome;
	CopyGenerator(Holder<Biome> biome) { super(new FixedBiomeSource(biome)); this.biome = biome; }
	@Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

	@Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		Piece piece = PIECES.get(chunk.getPos().toLong());
		if (piece != null) {
			LevelChunkSection[] to = chunk.getSections();
			for (int i = 0; i < Math.min(to.length, piece.sections.length); i++) if (piece.sections[i] != null) to[i] = copy(piece.sections[i]);
			piece.extras.forEach(tag -> chunk.setBlockEntityNbt(tag.copy()));
			Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
		}
		return CompletableFuture.completedFuture(chunk);
	}

	@Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) { return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, Stream.empty()); }
	@Override public void createStructures(RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager structures, ChunkAccess chunk, StructureTemplateManager templates, ResourceKey<Level> level) {}
	@Override public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) {}
	@Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {}
	@Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
	@Override public void spawnOriginalMobs(WorldGenRegion region) {}
	/** Nothing comes to life by itself in here. */
	@Override public WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structures, MobCategory kind, BlockPos pos) { return WeightedList.of(); }

	@Override public int getGenDepth() { return 384; }
	@Override public int getSeaLevel() { return -63; }
	@Override public int getMinY() { return -64; }
	@Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) { return level.getMinY(); }
	@Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		BlockState[] air = new BlockState[level.getHeight()];
		Arrays.fill(air, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
		return new NoiseColumn(level.getMinY(), air);
	}
	@Override public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {}
}
