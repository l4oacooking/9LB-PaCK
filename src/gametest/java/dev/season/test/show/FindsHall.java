package dev.season.test.show;

import static dev.season.test.show.FindsKit.*;

import dev.season.api.Clock;
import dev.season.museum.Exhibit;
import dev.season.museum.Halls;
import dev.season.museum.Kinds;
import dev.season.museum.Museum;
import dev.season.museum.StandBlock;
import dev.season.museum.StandEntity;
import dev.season.museum.Wing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The museum of the photos: a long white hall under a glass roof, a dinosaur of bones at its end, and about 70 stands. The front is in the south, x = 0 is the middle, y = 0 the floor. */
final class FindsHall {
	/** Where the columns stand. */
	private static final int[] RIBS = { -14, -10, -6, -2, 2, 6, 10, 14 };
	private final Site s;
	/** Thing, stand and front of every place, in the order in which the best things are put on them. */
	record Place(BlockPos at, StandBlock kind, Direction front) {}
	final List<Place> pedestals = new ArrayList<>(), cases = new ArrayList<>(), frames = new ArrayList<>();
	BlockPos desk, egg;

	FindsHall(Site s) { this.s = s; }

	private static boolean rib(int z) { for (int r : RIBS) if (r == z) return true; return false; }

	void build() {
		// What it stands on, so that the land may go up and down below it.
		s.fill(-11, -3, -18, 11, 0, 18, Blocks.QUARTZ_BRICKS);
		s.fill(-9, -3, 18, 9, 0, 22, Blocks.QUARTZ_BRICKS);
		s.fill(-10, 1, -17, 10, 20, 17, Blocks.AIR);
		floor();
		walls();
		roof();
		columns();
		lamps();
		bones();
		stands();
		front();
	}

	/** The hall is as wide as the whole house at its end, where the bones stand. */
	private static boolean wide(int z) { return z <= -7; }

	private void floor() {
		for (int x = -9; x <= 9; x++) for (int z = -16; z <= 16; z++) {
			int a = Math.abs(x);
			s.put(x, 0, z, a >= 6 && !wide(z) ? (z + 100) % 4 == 2 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_PLANKS : a == 5 && !wide(z) ? Blocks.CHISELED_QUARTZ_BLOCK : (x + z & 1) == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_ANDESITE);
			if (a <= 1 && z >= -6) s.put(x, 1, z, Blocks.RED_CARPET);
		}
		for (int z : new int[] { -2, 6, 14 }) for (int side = -1; side <= 1; side += 2) { s.put(side * 4, 0, z, Blocks.MOSS_BLOCK); s.put(side * 4, 1, z, Blocks.FLOWERING_AZALEA); }
	}

	private void walls() {
		for (int side = -1; side <= 1; side += 2) for (int z = -17; z <= 17; z++) {
			int x = side * 10;
			boolean post = rib(z) || Math.abs(z) == 17, wide = wide(z);
			// Every second bay is a dark panel for the frames.
			int bay = Math.floorMod(z + 14, 8);
			Block panel = bay > 4 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.QUARTZ_BRICKS;
			int high = wide ? 11 : 8;
			for (int y = 1; y <= high; y++) s.put(x, y, z, post ? y == 1 || y == high ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR : y == 1 ? Blocks.STRIPPED_DARK_OAK_WOOD : y <= 4 ? panel : y == high ? Blocks.SMOOTH_QUARTZ : Blocks.QUARTZ_BRICKS);
			if (!post) for (int y = 5; y <= high - 1; y++) s.join(x, y, z, Blocks.GLASS_PANE);
			if (wide) {
				// Glass above, held by dark beams from wall to wall.
				for (int a = 5; a <= 10; a++) { s.put(side * a, 12, z, rib(z) || a == 10 || z == -7 || z == -17 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.GLASS); if (rib(z) && a < 10) s.put(side * a, 11, z, slab(Blocks.DARK_OAK_SLAB, true)); }
				s.put(side * 5, 11, z, Blocks.SMOOTH_QUARTZ);
				if (Math.abs(z) < 17) s.put(side * 4, 11, z, stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true));
				continue;
			}
			// The ceiling of the aisle, with a moulding along the wall.
			for (int a = 6; a <= 9; a++) if (Math.abs(z) < 17) s.put(side * a, 8, z, rib(z) ? Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState());
			for (int a = 6; a <= 11; a++) s.put(side * a, 9, z, slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
			// The wall of the nave above the columns.
			s.put(side * 5, 8, z, Blocks.SMOOTH_QUARTZ);
			for (int y = 9; y <= 10; y++) if (rib(z)) s.put(side * 5, y, z, Blocks.QUARTZ_PILLAR); else s.join(side * 5, y, z, Blocks.GLASS_PANE);
			s.put(side * 5, 11, z, Blocks.SMOOTH_QUARTZ);
			s.put(side * 6, 11, z, stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.WEST : Direction.EAST, true));
			if (Math.abs(z) < 17) s.put(side * 4, 11, z, stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true));
			// Above the aisle the wide part is closed with glass.
			if (z == -6) for (int a = 6; a <= 10; a++) for (int y = 9; y <= 12; y++) if (y == 9 || y == 12 || a == 10) s.put(side * a, y, z, Blocks.SMOOTH_QUARTZ); else s.join(side * a, y, z, Blocks.GLASS_PANE);
		}
		for (int x = -9; x <= 9; x++) {
			int a = Math.abs(x);
			for (int y = 1; y <= 11; y++) s.put(x, y, -17, y == 1 || y == 11 || a == 9 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_PLANKS);
			for (int y = 1; y <= (a >= 5 ? 8 : 11); y++) {
				boolean door = a <= 1 && y <= 5;
				s.put(x, y, 17, door ? Blocks.AIR : a == 2 && y <= 5 || a == 5 ? Blocks.QUARTZ_PILLAR : a <= 2 && y == 6 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_BRICKS);
			}
		}
		for (int x = -3; x <= 3; x++) for (int y = 8; y <= 10; y++) s.join(x, y, 17, Blocks.GLASS_PANE);
		// The two short walls of the aisles have something green in front of them.
		for (int side = -1; side <= 1; side += 2) for (int x = 6; x <= 9; x++) {
			s.put(side * x, 0, 16, Blocks.MOSS_BLOCK);
			s.put(side * x, 1, 16, x % 2 == 0 ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA);
			if (x < 7) continue;
			for (int z : new int[] { -16, -7 }) { s.put(side * x, 0, z, Blocks.MOSS_BLOCK); s.put(side * x, 1, z, x == 8 ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA); }
		}
	}

	private void roof() {
		for (int z = -17; z <= 17; z++) for (int i = 0; i <= 4; i++) for (int side = -1; side <= 1; side += 2) {
			int x = side * (4 - i), y = 12 + i;
			boolean end = Math.abs(z) == 17, rib = rib(z) || end;
			s.put(x, y, z, rib ? Blocks.STRIPPED_DARK_OAK_WOOD : i == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.GLASS);
			if (rib && !end) s.put(x, y - 1, z, i == 0 ? stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true) : i == 4 ? Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState() : stair(Blocks.DARK_OAK_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true));
			if (end) for (int b = 11; b < y; b++) s.put(x, b, z, b == 11 ? Blocks.SMOOTH_QUARTZ : Blocks.GLASS);
		}
	}

	private void columns() {
		for (int z : RIBS) for (int side = -1; side <= 1; side += 2) {
			if (wide(z)) continue;
			int x = side * 5;
			for (int y = 1; y <= 7; y++) s.put(x, y, z, y == 1 || y == 7 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
			s.put(x, 7, z - 1, stair(Blocks.QUARTZ_STAIRS, Direction.SOUTH, true));
			s.put(x, 7, z + 1, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, true));
			s.put(side * 4, 7, z, stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true));
			s.put(side * 6, 7, z, stair(Blocks.QUARTZ_STAIRS, side > 0 ? Direction.WEST : Direction.EAST, true));
		}
	}

	private void lamps() {
		for (int z : new int[] { 10, 2 }) {
			for (int y = 12; y <= 14; y++) s.put(0, y, z, axis(Blocks.IRON_CHAIN, Direction.Axis.Y));
			s.join(0, 11, z, Blocks.DARK_OAK_FENCE);
			for (Direction d : Direction.Plane.HORIZONTAL) {
				for (int f = 1; f <= 2; f++) s.join(d.getStepX() * f, 11, z + d.getStepZ() * f, Blocks.DARK_OAK_FENCE);
				s.put(d.getStepX() * 2, 10, z + d.getStepZ() * 2, lantern(Blocks.LANTERN, true));
				s.put(d.getStepX(), 10, z + d.getStepZ(), lantern(Blocks.LANTERN, true));
			}
			s.put(0, 10, z, lantern(Blocks.LANTERN, true));
		}
		for (int z = -4; z <= 12; z += 4) for (int side = -1; side <= 1; side += 2) { s.put(side * 7, 7, z, axis(Blocks.IRON_CHAIN, Direction.Axis.Y)); s.put(side * 7, 6, z, lantern(Blocks.LANTERN, true)); }
		// Light on the bones.
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 3; y <= 9; y += 3) s.put(side * 7, y, -17, Blocks.OCHRE_FROGLIGHT);
			for (int z : new int[] { -8, -15 }) { s.put(side * 7, 11, z, axis(Blocks.IRON_CHAIN, Direction.Axis.Y)); s.put(side * 7, 10, z, lantern(Blocks.LANTERN, true)); }
		}
	}

	/** Bones of something that lived here before the first player, put together again. It stands across the hall and looks to the west. */
	private void bones() {
		Random r = new Random(4);
		for (int x = -8; x <= 8; x++) for (int z = -15; z <= -9; z++) {
			boolean edge = Math.abs(x) == 8 || z == -9 || z == -15;
			s.put(x, 1, z, edge ? Blocks.POLISHED_BLACKSTONE_BRICKS : r.nextInt(3) == 0 ? Blocks.COARSE_DIRT : r.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.SAND);
			if (!edge && r.nextInt(6) == 0) s.put(x, 2, z, s.get(x, 1, z).is(Blocks.COARSE_DIRT) ? Blocks.FERN : s.get(x, 1, z).is(Blocks.SAND) ? Blocks.DEAD_BUSH : Blocks.AIR);
		}
		int c = -12;
		for (int d = -1; d <= 1; d++) {
			// The head.
			for (int x = -4; x <= -2; x++) bone(x, 10, c + d, Direction.Axis.X);
			for (int x = -5; x <= -2; x++) { bone(x, 9, c + d, Direction.Axis.X); bone(x, 7, c + d, Direction.Axis.X); }
			bone(-2, 8, c + d, Direction.Axis.Y);
			tooth(-5, 8, c + d, true);
			if (d == 0) continue;
			tooth(-4, 8, c + d, true);
			tooth(-3, 8, c + d, true);
			s.put(-3, 9, c + d, Blocks.BLACK_CONCRETE);
			// Ribs with air between them, small arms, and the hip.
			for (int x = 0; x <= 3; x++) for (int y = 5; y <= 6; y++) s.put(x, y, c + d, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.DOWN));
			bone(-1, 6, c + d, Direction.Axis.Y);
			bone(-1, 5, c + d, Direction.Axis.Y);
			s.put(-2, 5, c + d, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.WEST));
			for (int x = 4; x <= 5; x++) for (int y = 6; y <= 7; y++) bone(x, y, c + d, Direction.Axis.Z);
		}
		for (int[] b : new int[][] { { -1, 9 }, { -1, 8 }, { 0, 8 }, { 0, 7 }, { 1, 7 }, { 2, 7 }, { 3, 7 }, { 4, 7 }, { 5, 7 }, { 6, 7 }, { 7, 6 }, { 8, 6 }, { 9, 5 }, { 0, 4 }, { 1, 4 }, { 2, 4 } }) bone(b[0], b[1], c, Direction.Axis.X);
		for (int[] b : new int[][] { { 4, 6 }, { 4, 5 }, { 3, 5 }, { 3, 4 }, { 4, 3 }, { 4, 2 }, { 3, 2 } }) bone(b[0], b[1], c + 2, b[1] == 2 ? Direction.Axis.X : Direction.Axis.Y);
		for (int[] b : new int[][] { { 5, 6 }, { 5, 5 }, { 6, 4 }, { 6, 3 }, { 6, 2 }, { 5, 2 } }) bone(b[0], b[1], c - 2, b[1] == 2 ? Direction.Axis.X : Direction.Axis.Y);
		s.put(2, 2, c + 2, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.WEST));
		s.put(4, 2, c - 2, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.WEST));
		// A chain keeps the visitors off.
		for (int x = -6; x <= 6; x++) s.put(x, 1, -7, Math.abs(x) % 3 == 0 ? Blocks.DARK_OAK_FENCE.defaultBlockState() : axis(Blocks.IRON_CHAIN, Direction.Axis.X));
	}
	private void bone(int x, int y, int z, Direction.Axis a) { s.put(x, y, z, axis(Blocks.BONE_BLOCK, a)); }
	private void tooth(int x, int y, int z, boolean down) { s.put(x, y, z, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, down ? Direction.DOWN : Direction.UP)); }

	private void stands() {
		egg = s.at(0, 1, -2);
		pedestals.add(new Place(egg, Museum.PEDESTAL, Direction.SOUTH));
		for (int z = 1; z <= 13; z += 3) for (int side = -1; side <= 1; side += 2) pedestals.add(new Place(s.at(side * 3, 1, z), Museum.PEDESTAL, Direction.SOUTH));
		for (int bay = 2; bay < 7; bay++) for (int side = -1; side <= 1; side += 2) {
			int m = -12 + bay * 4;
			Direction in = side > 0 ? Direction.WEST : Direction.EAST;
			for (int z = m - 1; z <= m + 1; z++) {
				if (bay % 2 == 0) {
					s.put(side * 9, 1, z, Blocks.STRIPPED_DARK_OAK_LOG);
					cases.add(new Place(s.at(side * 9, 2, z), Museum.CASE, in));
				} else for (int y = 2; y <= 3; y++) frames.add(new Place(s.at(side * 9, y, z), Museum.FRAME, in));
			}
			// Somewhere to sit down in front of the pictures.
			if (bay % 2 == 1) for (int z = m; z <= m + 1; z++) s.put(side * 6, 1, z, stair(Blocks.DARK_OAK_STAIRS, side > 0 ? Direction.WEST : Direction.EAST, false));
		}
		desk = s.at(0, 1, 6);
	}

	/** Steps, a porch of white columns and a gable, and a path through the garden. */
	private void front() {
		s.fill(-8, 0, 18, 8, 0, 21, Blocks.SMOOTH_QUARTZ);
		for (int x = -9; x <= 9; x++) {
			s.put(x, 0, 22, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
			s.put(x, -1, 22, Blocks.QUARTZ_BRICKS);
			s.put(x, -1, 23, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
		}
		for (int x : new int[] { -8, -5, -2, 2, 5, 8 }) {
			for (int y = 1; y <= 7; y++) s.put(x, y, 21, y == 1 || y == 7 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
			s.put(x, 6, 20, Blocks.AIR);
		}
		s.fill(-9, 8, 18, 9, 8, 22, Blocks.SMOOTH_QUARTZ);
		for (int x = -9; x <= 9; x++) s.put(x, 8, 23, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, true));
		for (int k = 0; k <= 4; k++) for (int x = -9 + 2 * k; x <= 9 - 2 * k; x++) {
			int left = 9 - 2 * k - Math.abs(x);
			for (int z = 18; z <= 22; z++) s.put(x, 9 + k, z, left < 2 ? slab(Blocks.DARK_OAK_SLAB, false).setValue(net.minecraft.world.level.block.SlabBlock.TYPE, left == 0 ? net.minecraft.world.level.block.state.properties.SlabType.BOTTOM : net.minecraft.world.level.block.state.properties.SlabType.DOUBLE) : Blocks.QUARTZ_BRICKS.defaultBlockState());
		}
		s.put(0, 10, 22, Blocks.CHISELED_QUARTZ_BLOCK);
		for (int x : new int[] { -6, -3, 3, 6 }) s.put(x, 7, 20, lantern(Blocks.LANTERN, true));
	}

	// ---- filling it ----

	private static final String[] ON_PEDESTALS = { "dragon_egg", "nether_star", "totem_of_undying", "elytra", "trident", "enchanted_golden_apple", "conduit", "mace", "heavy_core", "beacon", "dragon_head" };
	private static final String[] IN_CASES = { "wither_skeleton_skull", "heart_of_the_sea", "sniffer_egg", "diamond", "echo_shard", "emerald", "netherite_ingot", "music_disc_pigstep", "ancient_debris", "amethyst_cluster", "axolotl_bucket", "recovery_compass", "golden_apple", "decorated_pot",
		"spore_blossom", "clock", "nautilus_shell", "goat_horn/ponder_goat_horn", "wither_rose", "music_disc_otherside", "pitcher_plant", "season:rubber_duck", "cake", "bell" };
	private static final String[] ON_WALLS = { "heart_pottery_sherd", "dune_armor_trim_smithing_template", "skull_pottery_sherd", "creeper_banner_pattern", "archer_pottery_sherd", "eye_armor_trim_smithing_template", "music_disc_cat", "painting", "music_disc_blocks", "howl_pottery_sherd", "music_disc_far", "netherite_upgrade_smithing_template",
		"friend_pottery_sherd", "vex_armor_trim_smithing_template", "explorer_pottery_sherd", "shield", "miner_pottery_sherd", "piglin_banner_pattern", "blade_pottery_sherd", "wild_armor_trim_smithing_template", "danger_pottery_sherd", "globe_banner_pattern", "prize_pottery_sherd", "music_disc_stal",
		"sheaf_pottery_sherd", "coast_armor_trim_smithing_template", "arms_up_pottery_sherd", "skull_banner_pattern", "music_disc_chirp", "rib_armor_trim_smithing_template", "angler_pottery_sherd", "tide_armor_trim_smithing_template", "music_disc_mellohi", "snort_pottery_sherd", "flower_banner_pattern", "brewer_pottery_sherd" };
	private static final Map<String, String> NAMES = Map.of("trident", "Poseidon", "mace", "Old Crusher", "elytra", "First Wings", "season:rubber_duck", "Sir Quacks", "totem_of_undying", "Not Today", "dragon_egg", "Do Not Boil");
	private static final Map<String, String> BY = Map.of("dragon_egg", "Zed", "elytra", "Nora", "trident", "Finn", "nether_star", "Rex", "mace", "Zed", "beacon", "Luna", "dragon_head", "Zed", "heavy_core", "Milo", "season:rubber_duck", "Kai", "diamond", "Nora");
	/** How often each of them found something first. */
	private static final String[] OFTEN = { "Nora", "Nora", "Nora", "Nora", "Nora", "Zed", "Zed", "Zed", "Zed", "Finn", "Finn", "Finn", "Luna", "Luna", "Luna", "Rex", "Rex", "Kai", "Milo" };

	private static String full(String id) { return id.contains(":") ? id : "minecraft:" + id; }

	/** Everything that was found in 12 days: what stands here, and what went home again. Goes through the museum's own hands, one thing after the other. */
	void open(MinecraftServer server, List<Actor> people) {
		Map<String, Actor> who = new java.util.HashMap<>();
		people.forEach(a -> who.put(a.profile.name(), a));
		var level = s.l;
		BlockState d = Museum.DESK.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.SOUTH);
		level.setBlock(desk, d, 3);
		clock(server, 2000);
		who.get("Nora").p.setPos(desk.getX() + .5, desk.getY(), desk.getZ() + 2);
		Museum.DESK.setPlacedBy(level, desk, d, who.get("Nora").p, new ItemStack(Museum.DESK));
		record Thing(String id, Place on) {}
		List<Thing> all = new ArrayList<>();
		Set<String> taken = new HashSet<>();
		List<List<Place>> places = List.of(pedestals, cases, frames);
		String[][] ids = { ON_PEDESTALS, IN_CASES, ON_WALLS };
		for (int k = 0; k < 3; k++) for (int i = 0; i < Math.min(ids[k].length, places.get(k).size()); i++) { all.add(new Thing(full(ids[k][i]), places.get(k).get(i))); taken.add(full(ids[k][i])); }
		Random r = new Random(11);
		for (Wing w : Wing.values()) for (Exhibit e : w.things) {
			double share = switch (w) { case ORES -> 1; case NETHER, FOOD, SEA -> .8; case PLANTS, CREATURES -> .7; case END -> .6; default -> .35; };
			if (!taken.contains(e.id()) && Kinds.all().contains(e) && e.pay() < 1000 && r.nextDouble() < share) all.add(new Thing(e.id(), null));
		}
		// Cheap things come first in a season, but not only.
		Map<Thing, Double> when = new java.util.HashMap<>();
		for (Thing x : all) when.put(x, Math.min(300, Exhibit.of(x.id).pay()) + r.nextDouble() * 420);
		all.sort(Comparator.comparingDouble(when::get));
		BlockPos spare = s.at(0, -1, 12);
		level.setBlock(spare, Museum.PEDESTAL.defaultBlockState(), 3);
		int n = 0;
		for (Thing x : all) {
			clock(server, 3000 + n++ * (11L * Clock.DAY) / all.size());
			Exhibit e = Exhibit.of(x.id);
			String key = x.id.startsWith("minecraft:") ? x.id.substring(10) : x.id;
			Actor a = who.get(BY.getOrDefault(key, OFTEN[r.nextInt(OFTEN.length)]));
			ItemStack thing = Kinds.stack(e, level.registryAccess());
			if (NAMES.containsKey(key)) thing.set(DataComponents.CUSTOM_NAME, Component.literal(NAMES.get(key)));
			BlockPos at = x.on == null ? spare : x.on.at;
			if (x.on != null) level.setBlock(at, x.on.kind.defaultBlockState().setValue(StandBlock.FACING, x.on.front), 3);
			a.p.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
			String said = Halls.put(a.p, (StandEntity) level.getBlockEntity(at), thing);
			if (!said.startsWith("The first")) Studio.note(x.id + ": " + said);
			if (x.on == null) Halls.take(a.p, at);
		}
		level.setBlock(spare, Blocks.QUARTZ_BRICKS.defaultBlockState(), 3);
		clock(server, 11 * Clock.DAY + 4000);
		Studio.note("museum: " + Halls.hall(server).ledger().count() + " kinds, " + Halls.hall(server).shown().size() + " on show");
	}
}
