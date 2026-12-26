package dev.season.missions;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.season.missions.Book.All;
import dev.season.missions.Book.End;
import dev.season.missions.Book.Page;
import dev.season.missions.Book.Past;
import dev.season.missions.Book.Running;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BookTest {
	private static final UUID A = new UUID(1, 2), B = new UUID(3, 4);
	private static ServerPlayer.RespawnConfig own;

	@BeforeAll static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		own = new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(5, 70, 5), 90, 0), false);
	}

	@Test void savesAndLoadsEverything() {
		All all = new All(777, Map.of(A, new Running("duck", B, 100, 20, 0, Optional.of(GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 64, -9))), 55, 8, Optional.of(own), true)),
			Map.of(B, new Page(List.of(new Past("bed", "Sam", 5, End.BUSTED, 0, "Ann")), 1, 2, 3, 4000)));
		JsonElement json = All.CODEC.encodeStart(JsonOps.INSTANCE, all).getOrThrow();
		assertEquals(all, All.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test void oldWorldsStillLoad() {
		assertEquals(new All(-1, Map.of(), Map.of()), All.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow());
		Past odd = Past.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"kind\":\"gone\",\"friend\":\"Sam\",\"at\":1,\"end\":\"something_new\"}")).getOrThrow();
		assertEquals(End.OFF, odd.end());
	}

	@Test void pageCountsAndForgetsTheOldest() {
		Page p = Page.EMPTY;
		for (int i = 0; i < 40; i++) p = p.with(new Past("bed", "Sam", i, End.DONE, 800, ""));
		p = p.with(new Past("duck", "Sam", 41, End.BUSTED, 0, "Ann")).caughtOne(400);
		assertEquals(40, p.done());
		assertEquals(1, p.busted());
		assertEquals(1, p.caught());
		assertEquals(40 * 800 + 400, p.earned());
		assertEquals(30, p.past().size());
		assertEquals(0, p.ago(Kind.DUCK));
		assertEquals(1, p.ago(Kind.BED));
		assertEquals(-1, p.ago(Kind.CAKE));
	}

	@Test void missionsOfALaterVersionAreDropped() {
		assertNull(Run.load(A, new Running("not_there", B, 0, 0, 0, Optional.empty(), 0, -1, Optional.empty(), false)));
		Running r = new Running("follow", B, 9, 8, 7, Optional.empty(), 0, -1, Optional.empty(), false);
		assertEquals(r, Run.load(A, r).save());
	}

	/** Otherwise a restart in the middle of the mission with the bed would take somebody's own bed away. */
	@Test void aRestartRemembersTheOwnBed() {
		Running r = new Running("bed", B, 9, 8, 7, Optional.empty(), 0, -1, Optional.of(own), true);
		assertEquals(r, Run.load(A, r).save());
		Running none = new Running("bed", B, 9, 8, 7, Optional.empty(), 0, -1, Optional.empty(), true);
		assertTrue(Run.load(A, none).bedKnown, "no bed at all is known, too");
	}

	@Test void missionsFromBeforeTheBedWasSavedStillLoad() {
		Running r = Running.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"kind\":\"bed\",\"friend\":\"" + B + "\",\"given\":1,\"left\":2}")).getOrThrow();
		assertEquals(new Running("bed", B, 1, 2, 0, Optional.empty(), 0, -1, Optional.empty(), false), r);
	}
}
