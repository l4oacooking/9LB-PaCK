package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.season.api.Clock;
import dev.season.workers.Guest.Can;
import dev.season.workers.Guest.Step;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Somebody comes along, stays, and goes back. */
class GuestTest {
	private static final UUID ANN = new UUID(7, 1), BOB = new UUID(7, 2);
	private static final long NOW = 500_000;

	// Before the places below, which need the game already.
	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static GlobalPos at(int x) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, 64, 0)); }
	private static final GlobalPos VILLAGE = at(0), WAY = at(900), HOUSE = at(5000), SECOND = at(9000);
	private static Person somebody() { return new Person(new UUID(1, 1), "Tariq", Trade.MASON, 4, 800, VILLAGE, Map.of(), Optional.empty(), 0); }
	private static Can can(Step s, Person p, UUID who, int others, boolean there) { return Guest.can(s, p, who, others, there, NOW); }
	private static Person hired(Person p, UUID customer, boolean dig) {
		return p.with(new Job(customer, 100, Pace.NORMAL, Level.OVERWORLD, BlockPos.ZERO, Optional.empty(), dig ? Optional.of(Job.Dig.start(Box.of(0, 0, 0, 2, 2, 2), 10, 27)) : Optional.empty(), dig ? Optional.empty() : Optional.of(new Job.Errand("stone", 64, NOW, NOW + 900, false)), List.of()));
	}

	@Test void theWholeWay() {
		Person p = somebody();
		assertEquals(VILLAGE, p.place());
		Person way = p.comes(ANN, WAY, NOW);
		assertTrue(way.onTheWay());
		assertEquals(WAY, way.place(), "on the way they wait where they are");
		assertEquals(VILLAGE, way.home(), "nothing is settled yet");
		Person lives = way.stays(HOUSE);
		assertFalse(lives.onTheWay());
		assertEquals(HOUSE, lives.place());
		assertEquals(HOUSE, lives.home());
		assertEquals(VILLAGE, lives.village(), "the old place is remembered");
		Person moves = lives.comes(ANN, HOUSE, NOW + 77).stays(SECOND);
		assertEquals(SECOND, moves.home());
		assertEquals(VILLAGE, moves.village(), "also after a second move");
		assertEquals(NOW, moves.guest().orElseThrow().left(), "gone from the village since the first day");
		assertEquals(p, moves.goesBack(), "as if nothing had been");
	}

	@Test void whoWaitsTooLongGoesHome() {
		assertEquals(somebody(), somebody().comes(ANN, WAY, NOW).givesUp(), "to the village");
		Person lived = somebody().comes(ANN, WAY, NOW).stays(HOUSE).comes(ANN, WAY, NOW).givesUp();
		assertEquals(HOUSE, lived.home(), "or to where they lived with the player");
		assertFalse(lived.onTheWay());
	}

	@Test void onlyTheirPlayerSendsThem() {
		Person way = somebody().comes(ANN, WAY, NOW), lives = way.stays(HOUSE);
		for (Step s : Step.values()) for (Person p : List.of(way, lives)) assertEquals(Can.NOT_YOURS, can(s, p, BOB, 0, true));
		assertEquals(Can.YES, can(Step.STAY, way, ANN, 0, true));
		assertEquals(Can.YES, can(Step.BACK, way, ANN, 0, true));
		assertEquals(Can.YES, can(Step.COME, lives, ANN, 0, true));
		assertEquals(Can.ALREADY, can(Step.COME, way, ANN, 0, true));
		assertEquals(Can.ALREADY, can(Step.STAY, lives, ANN, 0, true));
		assertEquals(Can.NOT_YOURS, can(Step.STAY, somebody(), ANN, 0, true));
		assertEquals(Can.NOT_YOURS, can(Step.BACK, somebody(), ANN, 0, true));
	}

	@Test void threeAndNoMore() {
		assertEquals(Can.YES, can(Step.COME, somebody(), ANN, Guest.MOST - 1, true));
		assertEquals(Can.FULL, can(Step.COME, somebody(), ANN, Guest.MOST, true));
		assertEquals(Can.YES, can(Step.COME, somebody().comes(ANN, WAY, NOW).stays(HOUSE), ANN, Guest.MOST, true), "who is with them already may move");
	}

	@Test void faceToFaceButHomeFromAnywhere() {
		Person way = somebody().comes(ANN, WAY, NOW);
		assertEquals(Can.FAR, can(Step.COME, somebody(), ANN, 0, false));
		assertEquals(Can.FAR, can(Step.STAY, way, ANN, 0, false));
		assertEquals(Can.YES, can(Step.BACK, way, ANN, 0, false));
	}

	@Test void workComesFirst() {
		Person p = somebody();
		assertEquals(Can.BUSY, can(Step.COME, hired(p, BOB, false), ANN, 0, true), "goods for somebody else");
		assertEquals(Can.YES, can(Step.COME, hired(p, ANN, false), ANN, 0, true), "their own goods come along");
		assertEquals(Can.BUSY, can(Step.COME, hired(p, ANN, true), ANN, 0, true), "a hole does not");
		assertEquals(Can.BUSY, can(Step.BACK, hired(p.comes(ANN, WAY, NOW).stays(HOUSE), BOB, false), ANN, 0, true));
	}

	@Test void whoIsAngryStaysButIsNotTrapped() {
		Person p = somebody().with(ANN, new Person.Customer(0, Optional.empty(), NOW + 100));
		assertEquals(Can.ANGRY, can(Step.COME, p, ANN, 0, true));
		assertEquals(Can.YES, can(Step.BACK, p.comes(ANN, WAY, NOW), ANN, 0, true));
	}

	@Test void aFreePlaceInTheVillageAfterSomeDays() {
		Person p = somebody().comes(ANN, WAY, NOW).stays(HOUSE);
		assertTrue(somebody().belongs(NOW) && p.belongs(NOW) && p.belongs(NOW + Guest.GONE - 1));
		assertFalse(p.belongs(NOW + Guest.GONE));
		assertTrue(p.goesBack().belongs(NOW + 100 * Clock.DAY));
	}

	@Test void savedAndReadItIsTheSame() {
		for (Person p : List.of(somebody(), somebody().comes(ANN, WAY, NOW), somebody().comes(ANN, WAY, NOW).stays(HOUSE), hired(somebody().comes(ANN, WAY, NOW).stays(HOUSE), BOB, false)))
			assertEquals(p, Person.CODEC.parse(NbtOps.INSTANCE, Person.CODEC.encodeStart(NbtOps.INSTANCE, p).getOrThrow()).getOrThrow());
	}

	/** As they were saved before 2026-12-27: nobody has a guest entry. */
	@Test void peopleFromOldWorldsCanBeRead() {
		String json = "{\"id\":\"00000000-0000-0001-0000-000000000001\",\"name\":\"Tariq\",\"trade\":\"MASON\",\"patience\":4,\"lowest\":800,\"home\":{\"dimension\":\"minecraft:overworld\",\"pos\":[0,64,0]}}";
		assertEquals(somebody(), Person.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow());
	}
}
