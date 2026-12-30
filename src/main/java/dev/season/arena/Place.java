package dev.season.arena;

import dev.season.Season;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** The piece of land of one match. It gets ready bit by bit while people are still deciding, so nobody has to wait and the game does not stutter. */
final class Place implements Land {
	/** Copying a chunk takes about a tenth of a millisecond; more per tick would not make it faster, because loading is what takes long. */
	private static final int PER_TICK = 12;
	/** Shapes with text or colours, which are nothing without their data. All other blocks with something inside start empty. */
	private static final Set<String> KEEP = Set.of("minecraft:sign", "minecraft:hanging_sign", "minecraft:banner", "minecraft:skull", "minecraft:decorated_pot");
	private static final Set<String> VALUABLE = Set.of("item", "LootTable", "LootTableSeed");

	final Game.Field field;
	final ServerLevel level;
	final int radius;
	/** Chunks around the middle that have to be there: the arena and a little more to look at. */
	private final int chunks;
	private BlockPos middle, center;
	/** Only for a copy: the middle in the real world, and what is still to be copied. */
	private ServerLevel from;
	private BlockPos source;
	private final List<ChunkPos> copy = new ArrayList<>();
	private final List<Long> pieces = new ArrayList<>();
	private int copies;
	private boolean open, laid;

	/** @throws IllegalStateException if there is no such world */
	Place(MinecraftServer server, Game.Field field, int radius) {
		this.field = field;
		this.radius = radius;
		level = Fields.level(server, field);
		if (level == null) throw new IllegalStateException("The world for tournaments is missing");
		chunks = (radius + 15) / 16 + 2;
		// The border still stands around the last match, also after a restart, and Minecraft puts no animals on land outside of it. Nobody is in there now: a new place is only made when no match is on.
		WorldBorder border = level.getWorldBorder();
		border.setCenter(0, 0);
		border.setSize(WorldBorder.MAX_SIZE);
		BlockPos corner = Fields.next(server);
		switch (field) {
			case WILD -> { middle = nice(corner); lay(); }
			case VOID -> { middle = corner.offset(8, 100, 8); lay(); }
			case HERE -> throw new IllegalArgumentException("That land is there already, see Here");
			case SPAWN_COPY -> {
				var spawn = server.getRespawnData();
				from = server.getLevel(spawn.dimension());
				if (from == null) from = server.overworld();
				source = spawn.pos();
				middle = corner.offset(source.getX() & 15, source.getY(), source.getZ() & 15);
				ChunkPos c = new ChunkPos(source);
				from.getChunkSource().addTicketWithRadius(Fields.TICKET, c, chunks);
				ChunkPos.rangeClosed(c, chunks).forEach(copy::add);
				copies = copy.size();
			}
		}
		open = true;
		// Nothing in here is worth writing to the disk, and saving would take time every time somebody goes in.
		level.noSave = true;
	}

	@Override public Game.Field field() { return field; }
	@Override public ServerLevel level() { return level; }
	@Override public int radius() { return radius; }

	private void lay() {
		laid = true;
		level.getChunkSource().addTicketWithRadius(Fields.TICKET, new ChunkPos(middle), chunks);
	}

	/** Out of some places close to each other the one with the most land: no sea, no river, no steep mountains. */
	private BlockPos nice(BlockPos corner) {
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		Climate.Sampler climate = level.getChunkSource().randomState().sampler();
		BlockPos best = corner;
		double most = -1;
		for (int i = 0; i < 36; i++) {
			BlockPos at = corner.offset(i % 6 * 640 + 8, 0, i / 6 * 640 + 8);
			double good = 0;
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
				Holder<Biome> b = generator.getBiomeSource().getNoiseBiome((at.getX() + dx * radius / 3) >> 2, 80 >> 2, (at.getZ() + dz * radius / 3) >> 2, climate);
				// The middle counts more than the edge.
				double weight = 1 + 0.5 * (3 - Math.max(Math.abs(dx), Math.abs(dz)));
				if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN)) weight *= -1;
				else if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_BEACH)) weight *= 0.2;
				else if (b.is(Biomes.SWAMP) || b.is(Biomes.MANGROVE_SWAMP) || b.is(BiomeTags.IS_JUNGLE) || b.is(Biomes.DARK_FOREST)) weight *= 0.5;
				good += weight;
			}
			if (good > most) { most = good; best = at; }
		}
		return best;
	}

	@Override public boolean ready() {
		if (center != null) return true;
		if (!laid) {
			int n = 0;
			for (var it = copy.iterator(); it.hasNext() && n < PER_TICK; ) {
				ChunkPos c = it.next();
				LevelChunk chunk = from.getChunkSource().getChunkNow(c.x, c.z);
				if (chunk == null) continue;
				ChunkPos to = new ChunkPos(c.x + (middle.getX() >> 4) - (source.getX() >> 4), c.z + (middle.getZ() >> 4) - (source.getZ() >> 4));
				CopyGenerator.PIECES.put(to.toLong(), piece(chunk, to));
				pieces.add(to.toLong());
				it.remove();
				n++;
			}
			if (!copy.isEmpty()) return false;
			from.getChunkSource().removeTicketWithRadius(Fields.TICKET, new ChunkPos(source), chunks);
			lay();
			return false;
		}
		if (there() < (2 * chunks + 1) * (2 * chunks + 1)) return false;
		if (field == Game.Field.VOID) center = middle;
		else {
			BlockPos g = field == Game.Field.SPAWN_COPY ? Fields.near(level, middle, 24) : Fields.stand(level, middle.getX(), middle.getZ(), 24);
			// Only air at the real spawn, for example in a world of islands.
			center = g.getY() < level.getMinY() ? middle : g;
		}
		WorldBorder border = level.getWorldBorder();
		border.setCenter(center.getX() + 0.5, center.getZ() + 0.5);
		border.setSize(radius * 2);
		border.setDamagePerBlock(0.4);
		border.setSafeZone(1);
		border.setWarningBlocks(6);
		return true;
	}

	private int there() {
		int n = 0;
		ChunkPos c = new ChunkPos(middle);
		for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) if (level.getChunkSource().getChunkNow(c.x + x, c.z + z) != null) n++;
		return n;
	}

	/** How far it is, 0 to 100. */
	@Override public int percent() {
		if (center != null) return 100;
		int all = (2 * chunks + 1) * (2 * chunks + 1);
		return copies == 0 ? 100 * there() / all : laid ? 50 + 50 * there() / all : 50 * (copies - copy.size()) / copies;
	}

	/** The middle, once it is {@link #ready}. */
	@Override public BlockPos center() { return center; }

	/** Lets go of the land. Nobody may be there any more. */
	@Override public void close() {
		if (!open) return;
		open = false;
		if (laid) level.getChunkSource().removeTicketWithRadius(Fields.TICKET, new ChunkPos(middle), chunks);
		else if (from != null) from.getChunkSource().removeTicketWithRadius(Fields.TICKET, new ChunkPos(source), chunks);
		pieces.forEach(CopyGenerator.PIECES::remove);
		// With this set Minecraft would never unload the chunks.
		level.noSave = false;
	}

	/** A copy of one chunk: the same blocks, but every container is empty and portals are gone. */
	static CopyGenerator.Piece piece(LevelChunk chunk, ChunkPos to) {
		LevelChunkSection[] sections = new LevelChunkSection[chunk.getSections().length];
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection s = chunk.getSections()[i];
			if (s.hasOnlyAir()) continue;
			sections[i] = CopyGenerator.copy(s);
			if (sections[i].maybeHas(Place::portal)) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
				if (portal(sections[i].getBlockState(x, y, z))) sections[i].setBlockState(x, y, z, Blocks.AIR.defaultBlockState(), false);
		}
		List<CompoundTag> extras = new ArrayList<>();
		for (BlockPos pos : chunk.getBlockEntitiesPos()) {
			BlockState state = chunk.getBlockState(pos);
			if (!state.hasBlockEntity() || portal(state)) continue;
			CompoundTag tag = new CompoundTag();
			try {
				CompoundTag real = chunk.getBlockEntityNbtForSaving(pos, chunk.getLevel().registryAccess());
				if (real != null && KEEP.contains(real.getStringOr("id", ""))) for (String key : real.keySet()) if (!VALUABLE.contains(key)) tag.put(key, real.get(key).copy());
			} catch (RuntimeException e) { Season.LOG.warn("A block at {} cannot be copied for a tournament", pos, e); tag = new CompoundTag(); }
			// Minecraft's own word for "make a new, empty one".
			if (tag.isEmpty()) tag.putString("id", "DUMMY");
			tag.remove("keepPacked");
			tag.putInt("x", to.getMinBlockX() + (pos.getX() & 15));
			tag.putInt("y", pos.getY());
			tag.putInt("z", to.getMinBlockZ() + (pos.getZ() & 15));
			extras.add(tag);
		}
		return new CopyGenerator.Piece(sections, List.copyOf(extras));
	}

	private static boolean portal(BlockState s) { return s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY); }
}
