package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.season.races.Route.Plate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RouteTest {
	private static final UUID A = new UUID(0, 1), OWNER = new UUID(0, 9);
	private static final ResourceKey<Level> HERE = ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld"));
	private static Plate p(int x) { return new Plate(new BlockPos(x, 64, 0), Direction.EAST, 0); }
	private static final Route ROUTE = new Route(HERE, false, 1, p(0), List.of(p(10), p(20), p(30)), Optional.of(p(40)));

	@Test void numbersOfThePlates() {
		assertEquals(0, ROUTE.number(new BlockPos(0, 64, 0)));
		assertEquals(2, ROUTE.number(new BlockPos(20, 64, 0)));
		assertEquals(-1, ROUTE.number(new BlockPos(40, 64, 0)));
		assertNull(ROUTE.number(new BlockPos(41, 64, 0)));
		assertEquals(p(0), ROUTE.plate(Course.START));
		assertEquals(p(40), ROUTE.plate(3));
		assertEquals(p(0), ROUTE.finish(null).plate(3), "on a round course the start is the finish");
	}

	@Test void takingOneOutMovesTheOthersUp() {
		Route r = ROUTE.without(new BlockPos(20, 64, 0));
		assertEquals(List.of(p(10), p(30)), r.checkpoints());
		assertEquals(2, r.number(new BlockPos(30, 64, 0)));
		assertTrue(ROUTE.without(new BlockPos(40, 64, 0)).finish().isEmpty());
		assertSame(ROUTE, ROUTE.without(new BlockPos(0, 64, 0)), "the start stays");
		assertSame(ROUTE, ROUTE.without(new BlockPos(5, 5, 5)));
	}

	@Test void swapping() {
		assertEquals(List.of(p(20), p(10), p(30)), ROUTE.move(0, 1).checkpoints());
		assertEquals(List.of(p(10), p(30), p(20)), ROUTE.move(2, -1).checkpoints());
		assertSame(ROUTE, ROUTE.move(0, -1));
		assertSame(ROUTE, ROUTE.move(2, 1));
		assertSame(ROUTE, ROUTE.move(99, -1));
	}

	@Test void nobodyRunsThisFar() {
		Vec3 here = new Vec3(0, 64, 0);
		assertFalse(Route.carried(here, here));
		assertFalse(Route.carried(here, new Vec3(7, 65, 0)), "a second of running that arrives at once");
		assertFalse(Route.carried(here, new Vec3(0, 30, 0)), "a long fall");
		assertTrue(Route.carried(here, new Vec3(8, 64, 8)));
		assertTrue(Route.carried(here, new Vec3(0, 80, 0)), "up a tower");
		assertTrue(Route.carried(here, new Vec3(0, 4, 0)), "faster than anybody falls");
		assertTrue(Route.carried(here, new Vec3(-5000, 64, 0)));
	}

	@Test void limits() {
		assertEquals(Route.MOST_REACH, ROUTE.reach(1, 500).checkpoints().get(1).reach());
		assertEquals(0, ROUTE.reach(-1, -4).start().reach());
		assertEquals(3, ROUTE.reach(3, 3).finish().orElseThrow().reach());
		assertEquals(1, ROUTE.laps(-3).laps());
		assertEquals(Route.MOST_LAPS, ROUTE.laps(Integer.MAX_VALUE).laps());
	}

	@Test void aBoatNeedsWiderPlates() {
		Route boats = ROUTE.reach(1, 5).boats(true);
		assertEquals(List.of(Route.BOAT_REACH, 5, Route.BOAT_REACH), boats.checkpoints().stream().map(Plate::reach).toList(), "what the builder has chosen stays");
		assertEquals(Route.BOAT_REACH, boats.start().reach());
		assertEquals(Route.BOAT_REACH, boats.fresh(new BlockPos(1, 2, 3), Direction.WEST).reach(), "plates that are added later, too");
		assertEquals(ROUTE.reach(1, 5), boats.boats(false), "and back again");
		assertSame(boats, boats.boats(true));
	}

	@Test void aTrackNeedsSomewhereToGo() {
		assertEquals("", ROUTE.problem());
		Route nothing = new Route(HERE, false, 1, p(0), List.of(), Optional.empty());
		assertFalse(nothing.problem().isEmpty());
		assertEquals("", nothing.add(p(5)).problem(), "a round course with one checkpoint");
	}

	@Test void crossingAPlate() {
		Plate plate = p(10);
		assertTrue(plate.crossed(new Vec3(8, 64, .5), new Vec3(10.5, 64, .5)), "stepping on it");
		assertTrue(plate.crossed(new Vec3(8, 65.2, .5), new Vec3(12, 65.2, .5)), "jumping over it");
		assertTrue(plate.crossed(new Vec3(5, 64, .5), new Vec3(16, 64, .5)), "faster than it is wide");
		assertFalse(plate.crossed(new Vec3(8, 64, 2.5), new Vec3(12, 64, 2.5)), "running past it");
		assertTrue(p(10).reach(2).crossed(new Vec3(8, 64, 2.5), new Vec3(12, 64, 2.5)), "with more reach that counts");
		assertFalse(plate.crossed(new Vec3(8, 69, .5), new Vec3(12, 69, .5)), "a bridge above it does not count");
		assertFalse(plate.crossed(new Vec3(8, 61, .5), new Vec3(12, 61, .5)), "nor does a tunnel below it");
	}

	@Test void length() {
		assertEquals(40, ROUTE.length());
		assertEquals(60, ROUTE.finish(null).length(), "a round course goes back to the start");
	}

	@Test void theRouteIsLockedWhileThereIsSomethingToLose() {
		Track t = Track.fresh(UUID.randomUUID(), "Cliff", OWNER, ROUTE);
		assertFalse(t.locked());
		assertTrue(t.ran(new Time(A, 100, List.of(), 0)).locked());
		assertTrue(t.paidIn(A, 5).locked());
		assertFalse(t.paidIn(A, 5).ran(new Time(A, 100, List.of(), 0)).unlocked().locked());
	}

	@Test void aFeeNeedsProof() {
		Track t = Track.fresh(UUID.randomUUID(), "Cliff", OWNER, ROUTE).open(true);
		assertTrue(t.fee(50).problem().length() > 0);
		assertFalse(t.fee(50).open(), "it closes, so nobody pays for something impossible");
		assertTrue(t.ran(new Time(A, 100, List.of(), 0)).fee(50).problem().length() > 0, "somebody else's run proves nothing to the builder");
		Track proven = t.ran(new Time(OWNER, 100, List.of(), 0)).fee(50);
		assertEquals("", proven.problem());
		assertTrue(proven.open());
		assertFalse(proven.route(ROUTE.laps(3)).proven(), "another route has to be shown again");
		assertEquals(Fees.MOST, proven.fee(Long.MAX_VALUE).fee());
		assertEquals(0, proven.fee(-5).fee());
	}

	@Test void theJackpotKnowsWhoPaid() {
		Track t = Track.fresh(UUID.randomUUID(), "Cliff", OWNER, ROUTE).paidIn(A, 40).paidIn(OWNER, 50).paidIn(A, 40).paidIn(A, 0);
		assertEquals(130, t.pot());
		assertEquals(Map.of(A, 80L, OWNER, 50L), t.jackpot());
	}

	@Test void survivesTheDisk() {
		Track t = Track.fresh(UUID.randomUUID(), "Cliff", OWNER, ROUTE.reach(1, 3).laps(4)).paidIn(A, 40).ran(new Time(OWNER, 100, List.of(20, 100), 3)).fee(25).open(true).earned(7).started();
		JsonElement json = Track.CODEC.encodeStart(JsonOps.INSTANCE, t).getOrThrow();
		assertEquals(t, Track.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test void oldWorldsWithoutTheNewerFieldsStillLoad() {
		var json = Track.CODEC.encodeStart(JsonOps.INSTANCE, Track.fresh(UUID.randomUUID(), "Cliff", OWNER, ROUTE)).getOrThrow().getAsJsonObject();
		for (String field : List.of("fee", "depth", "open", "proven", "best", "jackpot", "runs", "earned")) json.remove(field);
		assertEquals("Cliff", Track.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().name());
	}
}
