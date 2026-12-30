package dev.season.concerts;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.concerts.Freight.Extra;
import dev.season.concerts.Freight.Piece;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What lies in a truck, with Minecraft's real blocks but without a world. */
class FreightTest {
	@BeforeAll static void game() { Mc.start(); }

	/** To the disk and back. */
	private static Freight again(Freight f) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		NbtIo.writeCompressed(f.write(), out);
		return Freight.read(NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray()), NbtAccounter.unlimitedHeap()), BuiltInRegistries.BLOCK);
	}
	private static CompoundTag data(int n) { CompoundTag t = new CompoundTag(); t.putInt("n", n); t.putString("CustomName", "\u0645\u0631\u062d\u0628\u0627 " + n); return t; }

	@Test void anyLoadComesBackFromTheDiskAsItWas() throws Exception {
		List<BlockState> states = new ArrayList<>();
		for (Block b : BuiltInRegistries.BLOCK) if (!b.defaultBlockState().isAir()) states.addAll(b.getStateDefinition().getPossibleStates());
		Random random = new Random(3);
		for (int round = 0; round < 40; round++) {
			int w = 1 + random.nextInt(24), h = 1 + random.nextInt(12), d = 1 + random.nextInt(24);
			List<Piece> pieces = new ArrayList<>();
			for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (random.nextInt(3) == 0)
				pieces.add(new Piece(x, y, z, states.get(random.nextInt(states.size())), random.nextInt(5) == 0 ? data(random.nextInt()) : null, random.nextInt(9) == 0));
			List<Extra> extras = List.of(new Extra(new UUID(round, 1), .5, 1.03125, -.2, new BlockPos(0, 1, 0), data(1)), new Extra(new UUID(round, 2), 2.25, 0, 7, null, data(2)));
			Freight f = new Freight(w, h, d, List.copyOf(pieces), extras);
			assertEquals(f, again(f));
		}
	}

	@Test void everyKindOfBlockCanBeWrittenDown() throws Exception {
		for (Block b : BuiltInRegistries.BLOCK) for (BlockState s : b.getStateDefinition().getPossibleStates()) if (!s.is(Blocks.AIR)) {
			Freight f = new Freight(1, 1, 1, List.of(new Piece(0, 0, 0, s, null, false)), List.of());
			assertEquals(s, Freight.read(f.write(), BuiltInRegistries.BLOCK).pieces().getFirst().state());
		}
	}

	@Test void aBlockOfAMissingModStopsEverything() {
		CompoundTag t = new Freight(2, 1, 1, List.of(new Piece(0, 0, 0, Blocks.STONE.defaultBlockState(), null, false), new Piece(1, 0, 0, Blocks.GLASS.defaultBlockState(), null, false)), List.of()).write();
		t.getListOrEmpty("palette").getCompoundOrEmpty(1).putString("Name", "groovebox:booth");
		Freight.Unreadable e = assertThrows(Freight.Unreadable.class, () -> Freight.read(t, BuiltInRegistries.BLOCK));
		assertTrue(e.getMessage().contains("groovebox"), e.getMessage());
	}

	@Test void aDamagedLoadIsNotReadInPart() {
		Freight f = new Freight(2, 1, 1, List.of(new Piece(1, 0, 0, Blocks.STONE.defaultBlockState(), data(1), false)), List.of());
		for (java.util.function.Consumer<CompoundTag> harm : List.<java.util.function.Consumer<CompoundTag>>of(t -> t.putIntArray("cells", new int[] {2}), t -> t.putIntArray("cells", new int[] {-1}), t -> t.putIntArray("cells", new int[] {0, 1}),
			t -> t.putIntArray("states", new int[] {1}), t -> t.putInt("w", 0), t -> t.remove("palette"), t -> t.getListOrEmpty("contents").getCompoundOrEmpty(0).putInt("n", 7))) {
			CompoundTag t = f.write();
			harm.accept(t);
			assertThrows(Freight.Unreadable.class, () -> Freight.read(t, BuiltInRegistries.BLOCK));
		}
		assertThrows(Freight.Unreadable.class, () -> Freight.read(new CompoundTag(), BuiltInRegistries.BLOCK));
	}

	@Test void turnedAllTheWayRoundEverythingIsAsBefore() {
		for (Block b : BuiltInRegistries.BLOCK) for (BlockState s : b.getStateDefinition().getPossibleStates()) {
			assertEquals(s, Packing.turned(Packing.turned(s, 1), 3), "right and left again");
			assertEquals(s, Packing.turned(Packing.turned(s, 2), 2), "half round twice");
			assertEquals(Packing.turned(s, 2), Packing.turned(Packing.turned(s, 1), 1), "two quarters are a half");
		}
		assertEquals(Direction.EAST, Packing.turned(Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH), 1).getValue(LadderBlock.FACING));
		// The tables of the furniture mods do not say how they turn, just like this plant.
		BlockState plant = Blocks.CHORUS_PLANT.defaultBlockState().setValue(PipeBlock.NORTH, true);
		assertEquals(Blocks.CHORUS_PLANT.defaultBlockState().setValue(PipeBlock.EAST, true), Packing.turned(plant, 1));
	}

	/** Both blocks of one thing, and whether a cut between them is noticed from both sides. */
	private static void pair(BlockState a, Direction way, BlockState b) {
		assertTrue(Packing.together(a, way, b), a + " " + way);
		assertTrue(Packing.together(b, way.getOpposite(), a), b + " " + way.getOpposite());
		for (Direction other : Direction.values()) if (other != way) assertFalse(Packing.together(a, other, a), a + " beside itself, " + other);
	}

	@Test void thingsOfTwoBlocksAreNotCut() {
		BlockState door = Blocks.OAK_DOOR.defaultBlockState();
		pair(door, Direction.UP, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		pair(Blocks.SUNFLOWER.defaultBlockState(), Direction.UP, Blocks.SUNFLOWER.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
		for (Direction to : Direction.Plane.HORIZONTAL) {
			BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, to);
			pair(bed, to, bed.setValue(BedBlock.PART, BedPart.HEAD));
			BlockState left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, to).setValue(ChestBlock.TYPE, ChestType.LEFT);
			pair(left, ChestBlock.getConnectedDirection(left), left.setValue(ChestBlock.TYPE, ChestType.RIGHT));
		}
		for (Direction to : Direction.values()) {
			BlockState base = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, to).setValue(PistonBaseBlock.EXTENDED, true), head = Blocks.PISTON_HEAD.defaultBlockState().setValue(PistonBaseBlock.FACING, to);
			assertTrue(Packing.together(base, to, head) && Packing.together(head, to.getOpposite(), base));
			assertFalse(Packing.together(base.setValue(PistonBaseBlock.EXTENDED, false), to, Blocks.STONE.defaultBlockState()));
		}
		for (Direction way : Direction.values()) {
			assertFalse(Packing.together(Blocks.OAK_PLANKS.defaultBlockState(), way, Blocks.OAK_PLANKS.defaultBlockState()));
			assertFalse(Packing.together(Blocks.CHEST.defaultBlockState(), way, Blocks.CHEST.defaultBlockState()), "two single chests side by side");
			assertFalse(Packing.together(Blocks.OAK_STAIRS.defaultBlockState(), way, Blocks.OAK_STAIRS.defaultBlockState()));
		}
	}

	@Test void onlyKeepsWhatItIsTold() {
		Freight f = new Freight(3, 1, 1, List.of(new Piece(0, 0, 0, Blocks.STONE.defaultBlockState(), null, false), new Piece(2, 0, 0, Blocks.STONE.defaultBlockState(), data(4), true)), List.of(new Extra(new UUID(1, 1), 0, 0, 0, null, data(5))));
		Freight left = f.only(p -> p.x() == 2, e -> false);
		assertEquals(1, left.pieces().size());
		assertEquals(3, left.w(), "places are still counted from the same corner");
		assertFalse(left.isEmpty());
		assertTrue(f.only(p -> false, e -> false).isEmpty());
		assertFalse(f.only(p -> false, e -> true).isEmpty(), "a single picture is worth keeping");
		assertEquals(1, f.contents());
	}
}
