package dev.season.arena;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Store;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

/** The two worlds tournaments are played in, and where in them the next one gets its place. */
final class Fields {
	static final ResourceKey<Level> WILD = ResourceKey.create(Registries.DIMENSION, Season.id("arena_wild")), VOID = ResourceKey.create(Registries.DIMENSION, Season.id("arena_void"));
	/** Keeps the land of a match loaded. Not saved, so nothing stays loaded after a crash. */
	static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Season.id("arena"), new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));
	/** The number of the next place. Every match gets a new one, so nobody ever finds what is left of an old match. */
	private static final Store<Integer> NEXT = new Store<>("arena_place", Codec.INT, () -> 0);
	/** Strongholds end at 24,000 blocks, so there is none out here and no way into the End. The world ends at 30,000,000; a row has 2000 places and there are thousands of rows. */
	static final int FAR = 1_000_000, APART = 10_000, ROW = 2000;
	/** Blocks that are ground, but bad to stand on. */
	private static final Set<Block> BAD = Set.of(Blocks.MAGMA_BLOCK, Blocks.CACTUS, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE, Blocks.POWDER_SNOW, Blocks.SWEET_BERRY_BUSH, Blocks.POINTED_DRIPSTONE);

	private Fields() {}

	static void init() { Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Season.id("arena_copy"), CopyGenerator.CODEC); }

	static boolean isArena(Level level) { return level.dimension() == WILD || level.dimension() == VOID || Mirror.is(level); }
	static ServerLevel level(MinecraftServer server, Game.Field field) { return server.getLevel(field == Game.Field.WILD ? WILD : VOID); }

	/** The corner block of the next free place; both numbers can be divided by 16. */
	static BlockPos next(MinecraftServer server) {
		int n = NEXT.get(server);
		NEXT.set(server, n + 1);
		return new BlockPos(FAR + n % ROW * APART, 0, n / ROW % ROW * APART);
	}

	/** Throws away the land of old matches. Only when the server starts, before anything of it is loaded, and only the folders of these three worlds. */
	static void clear(MinecraftServer server) {
		Path root = server.getWorldPath(LevelResource.ROOT);
		for (ResourceKey<Level> key : new ResourceKey[] { WILD, VOID, Mirror.KEY }) {
			Path dir = DimensionType.getStorageFolder(key, root);
			// The copy of the world has the same land at the same place as the real one, so it is looked at twice that this is not the real one.
			if (!dir.equals(root.resolve("dimensions").resolve(Season.ID).resolve(key.identifier().getPath())) || Files.isSymbolicLink(dir)) { Season.LOG.error("{} is not a folder of tournaments, nothing in it is touched", dir); continue; }
			for (String part : new String[] { "region", "entities", "poi" }) try { delete(dir.resolve(part)); } catch (IOException e) { Season.LOG.warn("Could not throw away the land of old tournaments in {}", dir, e); }
		}
	}
	private static void delete(Path dir) throws IOException {
		if (!Files.isDirectory(dir)) return;
		Files.walkFileTree(dir, new SimpleFileVisitor<>() {
			@Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
			@Override public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException { if (e != null) throw e; Files.delete(d); return FileVisitResult.CONTINUE; }
		});
	}

	static Spots.Kind kind(ServerLevel level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (s.isAir()) return Spots.Kind.FREE;
		if (!s.getFluidState().isEmpty() && s.getCollisionShape(level, pos).isEmpty() || BAD.contains(s.getBlock()) || s.is(BlockTags.FIRE)) return Spots.Kind.LIQUID;
		if (s.getCollisionShape(level, pos).isEmpty()) return Spots.Kind.FREE;
		return s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.BAMBOO) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) ? Spots.Kind.TREE : Spots.Kind.SOLID;
	}

	/** See {@link Spots#ground}; one below the bottom if there is nothing at all. */
	static BlockPos ground(ServerLevel level, int x, int z) {
		int top = Math.min(level.getMaxY(), level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		return new BlockPos(x, Spots.ground(top, level.getMinY(), y -> kind(level, p.set(x, y, z))), z);
	}

	/** A place to stand that is about as high as this one, for a town: beside a house instead of on its roof. As good as {@link #stand} if there is only one height. */
	static BlockPos near(ServerLevel level, BlockPos at, int search) {
		BlockPos best = null;
		double least = Double.MAX_VALUE;
		for (int dx = -search; dx <= search; dx++) for (int dz = -search; dz <= search; dz++) {
			double off = Math.hypot(dx, dz);
			if (off >= least) continue;
			BlockPos g = ground(level, at.getX() + dx, at.getZ() + dz);
			if (g.getY() < level.getMinY() || kind(level, g) != Spots.Kind.SOLID) continue;
			double bad = Spots.detour(off, g.getY() + 1 - at.getY());
			if (bad < least) { least = bad; best = g; }
		}
		return best != null ? best : ground(level, at.getX(), at.getZ());
	}

	/** The best place to stand near here: on dry ground, not on a tree, not on fire. */
	static BlockPos stand(ServerLevel level, int x, int z, int search) {
		BlockPos first = ground(level, x, z);
		for (int r = 0; r <= search; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
			if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
			BlockPos g = ground(level, x + dx, z + dz);
			if (g.getY() >= level.getMinY() && kind(level, g) == Spots.Kind.SOLID) return g;
		}
		return first;
	}
}
